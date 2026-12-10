# Agent instructions

## Git

- Commit as **绘山雷霆** `<1464598950@qq.com>` (`git config user.name` / `user.email`). Do not use `Cursor Agent`.
- Commit messages (subject and body) must be in **Chinese**. Prefer clear, imperative summaries such as `文档：…` / `修复：…` / `功能：…` / `重构：…` / `部署：…` / `数据库：…`.
- Default branch is **master**. Keep local and remote in sync; prefer working on `master` unless a feature branch is explicitly required.
- Remotes: **gitee** (`painted-mountain-thunder/super-typing`) is the primary mirror, **github** (`shelter-hope/superTyping`) is the secondary. There is no `origin`; after finishing work push to both (`git push gitee master` / `git push github master`).
- Never commit `.idea/`. `.trae/rules/project-rules.md` is project rules, not local state: keep it in sync when conventions change.

## Backend structure (typingGame)

- Use the [project rules](.trae/rules/project-rules.md) for shared requirements, checks (§1.2) and exceptions (§23). The [backend spec](typingGame/docs/backend-structure-spec.md) governs backend layout, layering and configuration; the [audit](docs/architecture/backend-structure-audit-and-plan.md) is a roadmap.
- Layout: `libs/kernel` + `libs/security` (libraries only) and one Maven module per Spring Boot service. No `common` module may come back. Kernel has **no JPA entities**.
- Use the seven-layer template where applicable; game-core's domain layout and existing repository exceptions are specified in backend spec §3.3.
- Controllers return DTOs only (never entities). Cross-service reads go through `support.client` → `/api/v1/internal/**`; the gateway returns 404 for any path containing `/internal/`.
- Database: `typingGame/DB/00-create-schemas.sql` creates empty schemas; each owning service migrates its tables with Flyway and uses `ddl-auto=validate`.

## Frontend structure (app-64)

See the [frontend guide](app-64/README.md) for page registration and API examples.

- Pages: `src/pages/` + register routes in `src/workbench/apps/<id>.tsx` / `registry.ts`.
- HTTP: only `src/services/<domain>.ts` via `db/client` `apiClient`. Do **not** import `@/db/api` (deprecated). No axios/fetch in pages/components/features.
- Domain logic: `src/features/`; reusable UI: `src/components/`; shell apps: `src/workbench/`.

## Intent comments

- Chinese intent comments on new/changed module headers, public APIs, cross-service clients, and non-obvious algorithms/branches.
- Ban comments that only restate code. Full checklist: `.trae/rules/project-rules.md` §9.1.

## Gates

- Backend: `cd typingGame; mvn -o test` (includes per-service `ArchitectureTest`).
- Migrations/deploy changes: `typingGame/deploy/verify-migrations.ps1`; running stack smoke: `typingGame/deploy/smoke.ps1` (scripts are UTF-8 **with BOM**, required by Windows PowerShell 5.1).
- Frontend: in `app-64/`, run `pnpm test` and `pnpm run build`.
