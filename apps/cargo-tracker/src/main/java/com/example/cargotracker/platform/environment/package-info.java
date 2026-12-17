/**
 * 環境の判定。起動時の守りが共通に使う、ステージング・本番かの判定を置く（ADR-027。Bolt 82）。業務の型と規則は置かない。
 * コンテキストから参照してよいのは、platform のうちこの名前付きインターフェースと {@code web} だけ。
 */
@org.springframework.modulith.NamedInterface("environment")
package com.example.cargotracker.platform.environment;
