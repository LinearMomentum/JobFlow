# JobFlow

面接準備・振り返りツール：Vue 3 シングルページフロントエンド + Spring Boot モジュラーモノリスバックエンド + PostgreSQL 16。

[中文版 README](README.md)

## ディレクトリ構成

```text
JobFlow/
├─ backend/       # Spring Boot 3.x / Java 21
├─ frontend/      # Vue 3 + TypeScript + Vite
├─ deploy/        # PostgreSQL Docker Compose
├─ scripts/       # ローカル環境スクリプト
├─ data/          # ローカル添付ファイルディレクトリ（実行時に生成、コミット対象外）
├─ docs/          # 三層設計文書（中国語 / 日本語）
├─ prototype/     # インタラクティブプロトタイプ（設計参考）
└─ *.md           # 要件、アーキテクチャ、データベース、API 設計文書
```

## 環境要件

- JDK 21 LTS
- Maven 3.10.x
- Node.js 20.19+
- Docker Desktop（PostgreSQL 16）
- PostgreSQL 16（Docker により提供）

## ワンクリック起動

以下のコマンドはプロジェクトルートで実行します。

`scripts\start-jobflow.cmd` をダブルクリックするか、PowerShell で次を実行します：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\start-jobflow.ps1"
```

スクリプトは JDK 21 / Maven / npm / Docker を自動確認し、PostgreSQL、バックエンド、フロントエンドを起動します。ヘルスチェックが通るのを待ってからブラウザを開きます。

## ワンクリック停止

`scripts\stop-jobflow.cmd` をダブルクリックするか、PowerShell で次を実行します：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\stop-jobflow.ps1"
```

既定ではフロントエンド（ポート 5173）とバックエンド（ポート 8080）のみを停止し、PostgreSQL は起動したままにします。

```powershell
# PostgreSQL も同時に停止する（データボリュームは保持）
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\stop-jobflow.ps1" -IncludeDatabase

# ポートが想定外のプロセスに占有されている場合に強制停止
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\stop-jobflow.ps1" -Force
```

## 手動起動

### 1. データベースの起動

```powershell
docker compose -f deploy/docker-compose.yml up -d
```

既定の接続情報：

```text
jdbc:postgresql://127.0.0.1:5432/jobflow
username: jobflow
password: jobflow_local_dev
```

### 2. バックエンドの起動

```powershell
cd backend
mvn spring-boot:run
```

- 既定プロファイル：`local`
- アドレス：`http://127.0.0.1:8080`
- ヘルスチェック：`http://127.0.0.1:8080/actuator/health`
- Swagger UI：`http://127.0.0.1:8080/swagger-ui.html`

開発モード（Vite プロキシ / CORS）：

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

### 3. フロントエンドの起動

```powershell
cd frontend
npm install
npm run dev
```

- アドレス：`http://localhost:5173`
- Vite は `/api` を `http://127.0.0.1:8080` にプロキシする

## データベースマイグレーション

バックエンド起動時に、Flyway が `backend/src/main/resources/db/migration` 配下のマイグレーションスクリプトを自動実行します。`V1__init.sql` は初期ベースラインであり、以降の変更は `V2`～`V8` などのマイグレーションで追加します。プロジェクトルートの `schema.sql` は現在の完全なスキーマであり、閲覧および新規データベース作成の参考用です。

`schema.sql` を手動で同時に実行しないでください。Flyway と競合します。

## 現在の基盤工程の範囲

- バックエンド：Spring Boot スケルトン、統一レスポンス/エラーコード、グローバル例外処理、requestId ログ、CORS、非同期スレッドプール、ローカルファイルストレージ、Flyway ベースライン、Actuator、Swagger。
- フロントエンド：レイアウト、ルーティングスケルトン、ナビゲーション、中国語/日本語切り替え、Element Plus、Pinia、Axios 統一インスタンス、API 型、画面プレースホルダー。
- データベース：PostgreSQL 16 Docker Compose、名前付きボリューム、ヘルスチェック、ローカルホストのみのポートマッピング。

## プロジェクトと面接ラウンド

プロジェクトの作成・編集時に応募経路を入力できます。一覧には所在地の地名部分のみを表示し、概要には住所全体を表示します。面接ラウンドごとに開始時刻と面接リンクを登録できます。概要では次回のリンクを確認できます。

[回帰テストの実行方法と確認項目](docs/ja/03-詳細設計/07-テスト設計.md)

## ドキュメント

- 中国語設計文書：ルート `*.md`
- 日本語設計文書：[docs/ja/README.md](docs/ja/README.md)
- インタラクティブプロトタイプ：[prototype/](prototype/)

## セキュリティ上の注意

- `.env`、`data/`、実際の API Key をコミットしないでください。
- 開発用の既定データベースパスワードはローカル環境専用です。本番または公開環境では環境変数で上書きしてください。
- AI API Key はアプリケーションが暗号化して保存します。ローカルマスターキーは `data/.ai-key` にあり、このディレクトリは無視対象です。

## ライセンス

[MIT](LICENSE)
