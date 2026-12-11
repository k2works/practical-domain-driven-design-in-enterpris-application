// 負荷テスト（screens.js）に渡す Cookie `SESSION` の値を、password と TOTP でログインして取る補助（Node 18 以上）。
//
// 使い方: node ops/loadtest/session.mjs <BASE_URL> <メール> <password> <TOTP の秘密（Base32）>
// 標準出力に SESSION の値だけを出す。開発用の利用者（dev-login）の値は application-dev.properties にある。
// ステージングの実在の利用者の秘密をコマンドラインに載せない（履歴に残る）。ステージングでは人がブラウザで取る。
import { createHmac } from 'node:crypto';

const [baseUrl, email, password, secret] = process.argv.slice(2);
if (!baseUrl || !email || !password || !secret) {
  console.error('使い方: node ops/loadtest/session.mjs <BASE_URL> <メール> <password> <TOTP の秘密>');
  process.exit(2);
}
if (/production/i.test(baseUrl)) {
  console.error('本番には向けません');
  process.exit(2);
}

const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';

function base32Decode(text) {
  let bits = 0;
  let value = 0;
  const bytes = [];
  for (const ch of text.replace(/=+$/, '').toUpperCase()) {
    value = (value << 5) | ALPHABET.indexOf(ch);
    bits += 5;
    if (bits >= 8) {
      bytes.push((value >>> (bits - 8)) & 0xff);
      bits -= 8;
    }
  }
  return Buffer.from(bytes);
}

/** RFC 6238（HMAC-SHA1、30 秒、6 桁）。 */
export function totp(base32Secret, nowMillis = Date.now()) {
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(nowMillis / 30000)));
  const hmac = createHmac('sha1', base32Decode(base32Secret)).update(counter).digest();
  const offset = hmac[hmac.length - 1] & 0x0f;
  const code = (hmac.readUInt32BE(offset) & 0x7fffffff) % 1000000;
  return String(code).padStart(6, '0');
}

const jar = new Map();

function remember(response) {
  for (const line of response.headers.getSetCookie()) {
    const [pair] = line.split(';');
    const index = pair.indexOf('=');
    jar.set(pair.slice(0, index), pair.slice(index + 1));
  }
}

function cookieHeader() {
  return [...jar].map(([name, value]) => `${name}=${value}`).join('; ');
}

async function request(path, options = {}) {
  const response = await fetch(`${baseUrl}${path}`, {
    redirect: 'manual',
    ...options,
    headers: { Cookie: cookieHeader(), ...(options.headers || {}) },
  });
  remember(response);
  return response;
}

async function csrfOf(path) {
  const response = await request(path);
  const html = await response.text();
  const match = html.match(/name="_csrf"[^>]*value="([^"]+)"/) || html.match(/value="([^"]+)"[^>]*name="_csrf"/);
  if (!match) {
    throw new Error(`${path} に CSRF のトークンがない（status ${response.status}）`);
  }
  return match[1];
}

function form(fields) {
  return {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(fields).toString(),
  };
}

const loginToken = await csrfOf('/login');
const passwordStep = await request('/login', form({ username: email, password, _csrf: loginToken }));
const passwordLocation = passwordStep.headers.get('location') || '';
if (!passwordLocation.includes('/login/totp')) {
  throw new Error(`password の段階が通らない（status ${passwordStep.status}、location ${passwordLocation}）`);
}
async function submitTotp() {
  const token = await csrfOf('/login/totp');
  return request('/login/totp', form({ code: totp(secret), _csrf: token }));
}

let totpStep = await submitTotp();
if ((totpStep.headers.get('location') || '').includes('totp-error')) {
  // 同じ窓のコードは再利用できない（直前に同じ利用者で取った場合）。次の窓まで待って 1 回だけやり直す。
  // totp-error の後は password の段階からやり直しになる
  await new Promise((resolve) => setTimeout(resolve, 30000 - (Date.now() % 30000) + 500));
  const retryToken = await csrfOf('/login');
  await request('/login', form({ username: email, password, _csrf: retryToken }));
  totpStep = await submitTotp();
}
const totpLocation = totpStep.headers.get('location') || '';
if (totpStep.status !== 302 || totpLocation.includes('/login')) {
  throw new Error(`TOTP の段階が通らない（status ${totpStep.status}、location ${totpLocation}）`);
}
if (!jar.has('SESSION')) {
  throw new Error('SESSION の Cookie がない');
}
console.log(jar.get('SESSION'));
