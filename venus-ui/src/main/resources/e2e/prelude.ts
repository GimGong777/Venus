import { appendFileSync, existsSync, readFileSync } from 'node:fs';

// 变量由平台经环境变量注入（值不进入用例文件）；变量太多超出环境变量长度上限时，平台改用临时文件并删除
const VARS: Record<string, string> = JSON.parse(
  process.env.VENUS_VARS_FILE ? readFileSync(process.env.VENUS_VARS_FILE, 'utf8') : (process.env.VENUS_VARS ?? '{}'),
);

// 解析 {{name}}；未定义变量直接抛错
function tpl(text: string): string {
  return text.replace(/\{\{\s*([A-Za-z0-9_.$-]+)\s*\}\}/g, (_, name: string) => {
    if (!Object.hasOwn(VARS, name)) throw new Error(`变量未定义: ${name}`);
    return VARS[name];
  });
}

// “包含”语义：转义正则元字符后构造正则
function re(text: string): RegExp {
  return new RegExp(text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
}

// 断言的期望值不能为空：空串对“包含”断言恒为真，会把失败的页面判成通过
function expectValue(text: string): string {
  if (text.trim() === '') throw new Error('断言期望值为空（检查变量取值）');
  return text;
}

type Ctx = { app: { screenshot(label?: string): Promise<string> }; browser: { url(): Promise<string> } };
type Opts = { failureStrategy: 'STOP' | 'CONTINUE'; stepsFile: string; stopFile: string; caseTimeoutMs: number };

// e2e 的错误对象带 code 而 message 里不含；带上错误码便于平台按码定位（如 LOCATOR_NOT_FOUND）
function errorText(e: unknown): string {
  if (typeof e === 'object' && e !== null && 'message' in e) {
    const message = String((e as { message: unknown }).message);
    const code = (e as { code?: unknown }).code;
    return typeof code === 'string' && code !== '' ? `${code}: ${message}` : message;
  }
  return String(e);
}

// 给不带 timeout 选项的调用（app.open）补上截止时间；超时后底层操作由 e2e 在用例结束时取消
function withDeadline<T>(deadline: number, onExpire: string, fn: Promise<T>): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const expired = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new Error(onExpire)), Math.max(0, deadline - Date.now()));
  });
  return Promise.race([fn, expired]).finally(() => clearTimeout(timer));
}

function createRecorder(ctx: Ctx, opts: Opts) {
  let failed = 0;
  let caseTimedOut = false;
  // 单用例总超时：到点后不再开始新的步骤，在途步骤按剩余时间计
  const deadline = Date.now() + opts.caseTimeoutMs;

  async function pageUrl(): Promise<string | null> {
    try {
      return await ctx.browser.url();
    } catch {
      return null;
    }
  }

  function record(sort: number, name: string, action: string, selector: string | null, fields: Record<string, unknown>) {
    appendFileSync(opts.stepsFile, JSON.stringify({ sort, name, action, selector, ...fields }) + '\n');
  }

  return {
    // 每条平台步骤调用一次：计时、捕获异常、失败截图、追加步骤记录
    async step(sort: number, name: string, action: string, selector: string | null,
               fn: () => Promise<string | void>) {
      if (existsSync(opts.stopFile)) throw new Error('VENUS_STOPPED');   // 停止请求在步骤间生效
      const remaining = deadline - Date.now();
      if (remaining <= 0) {
        caseTimedOut = true;
        record(sort, name, action, selector, {
          status: 'FAILED', durationMs: 0, pageUrl: await pageUrl(), screenshot: null,
          error: 'VENUS_CASE_TIMEOUT: 用例超出总超时，该步骤未执行',
        });
        throw new Error('VENUS_CASE_TIMEOUT');
      }
      const started = Date.now();
      let status = 'SUCCESS';
      let error: string | null = null;
      let screenshot: string | null = null;
      let caught: unknown = null;
      try {
        const shot = await withDeadline(deadline, 'VENUS_CASE_TIMEOUT: 用例超出总超时', fn());
        if (typeof shot === 'string') screenshot = shot;
      } catch (e) {
        caught = e;
        status = 'FAILED';
        error = errorText(e);
        if (error.startsWith('VENUS_CASE_TIMEOUT')) caseTimedOut = true;
        try {
          screenshot = await ctx.app.screenshot(`step-${sort}`);   // 页面不可用时忽略，由 e2e 的 attempt 截图兜底
        } catch { /* ignore */ }
      }
      record(sort, name, action, selector, {
        status, durationMs: Date.now() - started, pageUrl: await pageUrl(), screenshot, error,
      });
      if (caught !== null) {
        failed++;
        // 总超时总是结束用例；其余按失败策略：STOP 重新抛出，e2e 立即结束用例
        if (caseTimedOut || opts.failureStrategy === 'STOP') throw caught;
      }
    },
    // 全部步骤执行后调用：有失败则抛出，使用例结果为 failed
    async finish() {
      if (failed > 0) throw new Error(`${failed} 个步骤失败`);
    },
  };
}
