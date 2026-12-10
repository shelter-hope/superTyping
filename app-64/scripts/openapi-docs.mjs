#!/usr/bin/env node
/**
 * OpenAPI 类型生成 PoC（评估用，不参与 build/test）。
 *
 * 用途：从运行中的后端服务拉取 `/{context-path}/v3/api-docs`，落盘为 JSON 快照，
 * 供 `npx openapi-typescript <file> -o src/types/generated/<svc>.d.ts` 生成候选类型，
 * 用来核对后端 DTO 与手写类型是否漂移。手写 `src/types/*.ts` 仍是唯一权威来源。
 *
 * 注意：admin-svc / lab-svc 的文档路径需要 JWT；网关也不聚合各服务文档，
 * 因此必须直连服务端口并在需要时携带 `--header "Authorization: Bearer <token>"`。
 *
 * 用法：
 *   node scripts/openapi-docs.mjs                       # 拉取全部服务（需服务已启动）
 *   node scripts/openapi-docs.mjs --service user-svc    # 只拉取 user-svc
 *   node scripts/openapi-docs.mjs --url http://host/v3/api-docs --name demo
 *   node scripts/openapi-docs.mjs --from-file tmp/spec.json --name demo
 */
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { basename, dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = dirname(fileURLToPath(import.meta.url));
const DEFAULT_OUT_DIR = resolve(SCRIPT_DIR, '../src/types/generated');

/** 服务名到文档地址的映射来自各服务 application.yml：server.port + context-path + springdoc 路径。 */
export const SERVICES = [
  { name: 'user-svc', url: 'http://localhost:8081/user-svc/v3/api-docs' },
  { name: 'game-core-svc', url: 'http://localhost:8082/game-core-svc/v3/api-docs' },
  { name: 'ai-svc', url: 'http://localhost:8083/ai-svc/v3/api-docs' },
  { name: 'chat-svc', url: 'http://localhost:8084/chat-svc/v3/api-docs' },
  { name: 'admin-svc', url: 'http://localhost:8085/admin-svc/v3/api-docs' },
  { name: 'lab-svc', url: 'http://localhost:8086/lab-svc/v3/api-docs' },
  { name: 'dict-svc', url: 'http://localhost:8087/dict-svc/v3/api-docs' },
  { name: 'auth-svc', url: 'http://localhost:8088/auth-svc/v3/api-docs' },
  { name: 'civ-svc', url: 'http://localhost:8089/civ-svc/v3/api-docs' },
];

const USAGE = `OpenAPI 类型生成 PoC

用法:
  node scripts/openapi-docs.mjs [选项]

选项:
  --service <name>   只拉取指定服务（可重复，取值见 SERVICES）
  --url <url>        拉取单个自定义文档地址（需配合 --name）
  --name <name>      自定义输出文件名（不含扩展名）
  --from-file <path> 读取本地 OpenAPI JSON（离线验证用，需配合 --name）
  --out <dir>        输出目录，默认 src/types/generated
  --header <k: v>    追加请求头（可重复，如 --header "Authorization: Bearer <token>"）
  --timeout <ms>     单次请求超时，默认 10000
  --help             显示本帮助`;

function parseArgs(argv) {
  const options = { outDir: DEFAULT_OUT_DIR, headers: {}, timeout: 10000 };

  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    const next = () => {
      i += 1;
      if (i >= argv.length) throw new Error(`${arg} 缺少取值`);
      return argv[i];
    };

    switch (arg) {
      case '--service':
        options.service = next();
        break;
      case '--url':
        options.url = next();
        break;
      case '--name':
        options.name = next();
        break;
      case '--from-file':
        options.fromFile = next();
        break;
      case '--out':
        options.outDir = resolve(process.cwd(), next());
        break;
      case '--header': {
        const header = next();
        const separator = header.indexOf(':');
        if (separator <= 0) throw new Error(`--header 需要 "key: value" 格式，收到: ${header}`);
        options.headers[header.slice(0, separator).trim()] = header.slice(separator + 1).trim();
        break;
      }
      case '--timeout':
        options.timeout = Number(next());
        break;
      case '--help':
      case '-h':
        options.help = true;
        break;
      default:
        throw new Error(`未知参数: ${arg}`);
    }
  }

  return options;
}

/** 统一校验文档结构，避免把 HTML 错误页当成 OpenAPI JSON 落盘。 */
function assertOpenApiDocument(document, source) {
  if (!document || typeof document !== 'object' || typeof document.openapi !== 'string') {
    throw new Error(`${source} 不是合法的 OpenAPI 文档（缺少 openapi 字段）`);
  }
  if (!document.paths || typeof document.paths !== 'object') {
    throw new Error(`${source} 缺少 paths 字段`);
  }
}

async function fetchDocument(url, headers, timeout) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeout);
  try {
    const response = await fetch(url, { headers, signal: controller.signal });
    if (!response.ok) {
      throw new Error(`HTTP ${response.status} ${response.statusText}`);
    }
    return await response.json();
  } finally {
    clearTimeout(timer);
  }
}

async function writeDocument(outDir, name, document) {
  await mkdir(outDir, { recursive: true });
  const target = join(outDir, `${name}.openapi.json`);
  await writeFile(target, `${JSON.stringify(document, null, 2)}\n`, 'utf-8');
  return target;
}

async function run(options) {
  if (options.help) {
    console.log(USAGE);
    return 0;
  }

  if (options.fromFile) {
    if (!options.name) throw new Error('--from-file 需要配合 --name');
    const document = JSON.parse(await readFile(resolve(process.cwd(), options.fromFile), 'utf-8'));
    assertOpenApiDocument(document, options.fromFile);
    const target = await writeDocument(options.outDir, options.name, document);
    console.log(`[ok] ${options.fromFile} -> ${target}`);
    return 0;
  }

  if (options.url) {
    if (!options.name) throw new Error('--url 需要配合 --name');
    const document = await fetchDocument(options.url, options.headers, options.timeout);
    assertOpenApiDocument(document, options.url);
    const target = await writeDocument(options.outDir, options.name, document);
    console.log(`[ok] ${options.url} -> ${target}`);
    return 0;
  }

  const targets = options.service
    ? SERVICES.filter((service) => service.name === options.service)
    : SERVICES;
  if (targets.length === 0) {
    throw new Error(`未找到服务: ${options.service}`);
  }

  let failures = 0;
  for (const service of targets) {
    try {
      const document = await fetchDocument(service.url, options.headers, options.timeout);
      assertOpenApiDocument(document, service.url);
      const target = await writeDocument(options.outDir, service.name, document);
      console.log(`[ok] ${service.name} -> ${target}`);
    } catch (error) {
      failures += 1;
      console.error(`[fail] ${service.name} (${service.url}): ${error instanceof Error ? error.message : error}`);
    }
  }

  if (failures > 0) {
    console.error(`\n${failures}/${targets.length} 个服务拉取失败；请确认服务已启动，admin/lab 需 --header 传 JWT。`);
    return 1;
  }
  return 0;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  run(parseArgs(process.argv.slice(2)))
    .then((code) => {
      process.exitCode = code;
    })
    .catch((error) => {
      console.error(error instanceof Error ? error.message : error);
      console.error(`\n${USAGE}`);
      process.exitCode = 2;
    });
}
