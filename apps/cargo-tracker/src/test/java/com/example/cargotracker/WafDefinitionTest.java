package com.example.cargotracker;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.interfaces.web.ExternalDataIngestionController;
import com.example.cargotracker.identity.application.internal.session.SessionPaths;
import com.example.cargotracker.identity.infrastructure.security.TotpAuthenticationFilter;
import com.example.cargotracker.quotation.interfaces.web.TransportRequestController;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * WAF の定義（Terraform）が、非機能要件の SEC-20 とアプリケーションの URL に合うことを確かめる（Bolt 95、#49）。実環境の WAF の振る舞いは確かめない
 * （{@code apply} の後に確かめる）。URL を変えたときや、ファイルを送る画面を足したときに、定義の直し忘れで失敗する。
 */
class WafDefinitionTest {

    private static final Path APPLICATION_MODULE = Path.of("../../ops/terraform/modules/application");
    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path CI = Path.of("../../.github/workflows/cargo-tracker-ci.yml");
    private static final String SIZE_LABEL = "awswaf:managed:aws:core-rule-set:SizeRestrictions_Body";

    @Test
    void 一般的な攻撃と既知の不正入力のマネージドルールを有効にする() throws IOException {
        assertThat(rule("aws-common")).contains("\"AWSManagedRulesCommonRuleSet\"");
        assertThat(rule("aws-known-bad-inputs")).contains("\"AWSManagedRulesKnownBadInputsRuleSet\"");
    }

    @Test
    void ログインと認証コードのPOSTを送信元ごとの流量で遮断する() throws IOException {
        String rule = rule("login-rate");

        assertRateBlock(rule, "var.login_rate_limit");
        Pattern paths = regexOf(rule);
        assertThat(List.of("/login", TotpAuthenticationFilter.URL))
                .allMatch(path -> paths.matcher(path).find());
        assertThat(List.of("/logout", "/login/totp/enroll", SessionPaths.PASSWORD_RESET_URL))
                .noneMatch(path -> paths.matcher(path).find());
    }

    @Test
    void passwordの再設定の依頼のPOSTを送信元ごとの流量で遮断する() throws IOException {
        String rule = rule("password-reset-rate");

        assertRateBlock(rule, "var.password_reset_rate_limit");
        Pattern paths = regexOf(rule);
        assertThat(paths.matcher(SessionPaths.PASSWORD_RESET_URL).find()).isTrue();
        assertThat(paths.matcher("/login").find()).isFalse();
    }

    @Test
    void 流量の上限は5分あたりログイン100回と再設定20回を既定にする() throws IOException {
        assertThat(variable("login_rate_limit")).containsPattern("default\\s*=\\s*100\\b");
        assertThat(variable("password_reset_rate_limit")).containsPattern("default\\s*=\\s*20\\b");
    }

    @Test
    void 本文の大きさの規則はファイルを送る経路のほかで遮断する() throws IOException {
        assertThat(rule("aws-common"))
                .containsPattern("rule_action_override\\s*\\{\\s*name\\s*=\\s*\"SizeRestrictions_BODY\"")
                .containsPattern("action_to_use\\s*\\{\\s*count\\s*\\{");
        String rule = rule("body-size");
        assertThat(rule)
                .contains(SIZE_LABEL)
                .containsPattern("not_statement\\s*\\{")
                .containsPattern("block\\s*\\{");
        assertThat(priority(rule)).isGreaterThan(priority(rule("aws-common")));

        Pattern uploads = regexOf(rule);
        String ingestions = basePath(ExternalDataIngestionController.class);
        String requests = basePath(TransportRequestController.class);
        assertThat(List.of(ingestions, requests, requests + "/TR-20261207-0001/versions"))
                .allMatch(path -> uploads.matcher(path).find());
        assertThat(List.of("/login", requests + "/TR-20261207-0001/withdrawal", ingestions + "/1", "/staff"))
                .noneMatch(path -> uploads.matcher(path).find());
    }

    @Test
    void ファイルを送る画面は例外の経路を決めた2つだけである() throws IOException {
        try (Stream<Path> templates = Files.walk(TEMPLATES)) {
            List<String> uploading = templates
                    .filter(Files::isRegularFile)
                    .filter(template -> read(template).contains("multipart/form-data"))
                    .map(template -> TEMPLATES.relativize(template).toString().replace('\\', '/'))
                    .sorted()
                    .toList();

            assertThat(uploading)
                    .as("画面を足したら、WAF の body-size の例外の経路も直す")
                    .containsExactly("externaldata/ingestions/new.html", "quotation/transport-requests/new.html");
        }
    }

    @Test
    void アプリケーションのTerraformの変更でCIが動く() throws IOException {
        assertThat(Files.readString(CI, StandardCharsets.UTF_8)).contains("- 'ops/terraform/modules/application/**'");
    }

    private static void assertRateBlock(String rule, String limit) {
        assertThat(rule)
                .containsPattern("rate_based_statement\\s*\\{")
                .containsPattern("aggregate_key_type\\s*=\\s*\"IP\"")
                .containsPattern("evaluation_window_sec\\s*=\\s*300\\b")
                .containsPattern("limit\\s*=\\s*" + Pattern.quote(limit))
                .containsPattern("search_string\\s*=\\s*\"POST\"")
                .containsPattern("action\\s*\\{\\s*block\\s*\\{");
    }

    private static String basePath(Class<?> controller) {
        return controller.getAnnotation(RequestMapping.class).value()[0];
    }

    private static int priority(String rule) {
        Matcher matcher = Pattern.compile("priority\\s*=\\s*(\\d+)").matcher(rule);
        assertThat(matcher.find()).isTrue();
        return Integer.parseInt(matcher.group(1));
    }

    private static Pattern regexOf(String rule) {
        Matcher matcher = Pattern.compile("regex_string\\s*=\\s*\"([^\"]+)\"").matcher(rule);
        assertThat(matcher.find()).as("経路の正規表現").isTrue();
        return Pattern.compile(matcher.group(1));
    }

    /** WAF の ACL の中の、名前が {@code name} の rule のブロック。 */
    private static String rule(String name) throws IOException {
        String main = Files.readString(APPLICATION_MODULE.resolve("main.tf"), StandardCharsets.UTF_8);
        String acl = block(main, main.indexOf("resource \"aws_wafv2_web_acl\" \"this\""));
        Matcher starts = Pattern.compile("(?m)^  rule\\s*\\{").matcher(acl);
        while (starts.find()) {
            String rule = block(acl, starts.start());
            if (Pattern.compile("(?m)^    name\\s*=\\s*\"" + Pattern.quote(name) + "\"")
                    .matcher(rule)
                    .find()) {
                return rule;
            }
        }
        throw new AssertionError("WAF に rule がない: " + name);
    }

    private static String variable(String name) throws IOException {
        String variables = Files.readString(APPLICATION_MODULE.resolve("variables.tf"), StandardCharsets.UTF_8);
        int start = variables.indexOf("variable \"" + name + "\"");
        assertThat(start).as("変数 " + name).isNotNegative();
        return block(variables, start);
    }

    /** {@code from} の後の最初の波括弧から、対応する閉じ括弧まで。 */
    private static String block(String text, int from) {
        int depth = 0;
        for (int index = text.indexOf('{', from); index < text.length(); index++) {
            char current = text.charAt(index);
            if (current == '{') {
                depth++;
            } else if (current == '}' && --depth == 0) {
                return text.substring(from, index + 1);
            }
        }
        throw new AssertionError("波括弧が閉じていない");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
