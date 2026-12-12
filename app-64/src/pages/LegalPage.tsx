// 法务文本页：用户协议与隐私政策，公开展示、无需登录；内容与实际数据实践保持一致
import { Link, useLocation } from 'react-router-dom';

interface LegalSection {
  title: string;
  paragraphs?: string[];
  items?: string[];
}

const TERMS_SECTIONS: LegalSection[] = [
  {
    title: '一、服务说明',
    paragraphs: [
      '键域（KeyDom，工程名 superTyping）提供中文打字训练、数据统计、训练建议与好友消息等功能。',
      '本服务属于工具类训练产品，不构成医疗、教育认证、职业资格或任何专业建议。训练结果仅供参考。',
    ],
  },
  {
    title: '二、账号与安全',
    items: [
      '使用完整功能需要注册账号，并保证用户名、密码的真实性与安全性。',
      '用户名长度为 3–50 个字符，密码长度为 6–100 个字符；不得冒用他人身份、使用违法或侵权名称。',
      '首次登录的默认口令账号必须先修改密码；请勿与他人共享账号。',
      '发现账号异常时，请尽快修改密码，并通过站内消息联系管理员。',
    ],
  },
  {
    title: '三、用户内容',
    items: [
      '你创建的自定义词库、发送的消息与向 AI 提交的内容由你自行负责。',
      '为提供服务之目的，你授予本服务在必要范围内存储、处理与展示上述内容的权利；该授权不改变内容归属。',
      '不得上传或发布违法、侵权、骚扰、欺诈或危害他人权益的内容。',
    ],
  },
  {
    title: '四、使用规范',
    items: [
      '禁止攻击、扫描、干扰服务，或绕过鉴权、限流与配额限制。',
      '禁止批量注册、恶意爬取、滥用开放 API，或以自动化方式刷取排行与统计。',
      '禁止利用本服务从事违反法律法规或公序良俗的活动。',
    ],
  },
  {
    title: '五、AI 功能',
    paragraphs: [
      'AI 教练的回复由外部大模型供应商生成，可能存在错误或不完整，请自行判断，不要将其作为唯一决策依据。',
      'AI 功能依赖外部配置；未配置或供应商不可用时，服务会返回降级提示。第三方数据处理规则见《隐私政策》。',
    ],
  },
  {
    title: '六、知识产权',
    paragraphs: [
      '平台的软件、界面、品牌与文档归运营方或相应权利人所有。',
      '你的训练记录与个人数据归你所有；平台可在去标识化后用于统计与产品改进。',
    ],
  },
  {
    title: '七、服务变更与终止',
    items: [
      '运营方可根据产品规划调整、暂停或终止部分功能，并尽量提前公告。',
      '你可以随时在设置页注销账号；注销后账号与相关业务数据将按《隐私政策》说明清理。',
      '违反本协议或法律法规时，运营方可限制或终止账号使用。',
    ],
  },
  {
    title: '八、免责与责任限制',
    paragraphs: [
      '运营方将尽力保障服务可用与数据安全，但不对不可抗力、第三方服务故障或网络原因导致的中断承担超出法律规定的责任。',
      '因你自身保管不当、违规使用或第三方原因造成的损失，由责任方承担。',
    ],
  },
  {
    title: '九、协议更新',
    paragraphs: [
      '本协议可能随功能与法规变化更新，更新后在页面公示生效日期。',
      '更新后继续使用本服务，视为接受更新后的协议；如不接受，请停止使用并注销账号。',
    ],
  },
  {
    title: '十、联系我们',
    paragraphs: ['如对本协议有疑问，请通过站内消息（消息中心）联系管理员。'],
  },
];

const PRIVACY_SECTIONS: LegalSection[] = [
  {
    title: '一、适用范围',
    paragraphs: [
      '本政策说明键域（KeyDom）收集哪些个人信息、用于什么目的、保留多久，以及你可以行使哪些权利。',
      '本政策适用于键域网页端及其后端服务；不适用于通过链接访问的第三方服务。',
    ],
  },
  {
    title: '二、我们收集的信息',
    items: [
      '账号信息：用户名、昵称、签名、头像。',
      '登录与安全信息：密码哈希、登录时间、失败次数与临时锁定状态。密码不会以明文形式保存。',
      '训练数据：对局模式、分数、速度、准确率、时长、怪物与轮次、字符统计与键位混淆。',
      '训练配置：训练目标、应用与模式偏好、自定义词库内容与导入文件。',
      '社交信息：好友关系、私聊与群聊消息、附件、贴纸使用与通知已读状态。',
      'AI 对话：会话标题、消息正文，以及在生成建议时使用的最近对局统计片段。',
      '日志信息：请求路径、traceId、错误堆栈等运行日志，用于排障与安全审计。',
    ],
    paragraphs: ['我们不收集身份证件、支付信息、精确定位、通讯录或设备唯一标识。'],
  },
  {
    title: '三、使用目的',
    items: [
      '提供训练、结算、统计、复盘与训练建议。',
      '实现好友与消息功能，以及通知触达。',
      '在你主动使用时调用 AI 教练生成建议。',
      '保障账号与系统安全、排查故障、满足审计要求。',
    ],
    paragraphs: ['我们不会将上述信息用于广告投放，也未接入第三方统计或广告 SDK。'],
  },
  {
    title: '四、存储与保留期限',
    items: [
      '账号与登录凭证：账号存续期间保存；注销后立即清理。',
      '对局明细与轮次：最长 24 个月，之后仅保留汇总统计。',
      '聊天消息与附件：最长 12 个月。',
      'AI 会话：最长 6 个月。',
      '通知：最长 3 个月。',
      '管理操作日志：最长 12 个月；应用运行日志集中保留 7 天。',
    ],
    paragraphs: [
      '自动清理任务默认关闭且默认仅试运行；运营方在目标环境确认影响范围后开启，并按上述期限删除。',
      '备份数据按备份策略轮转，超过保留期的备份会被覆盖。',
    ],
  },
  {
    title: '五、第三方共享',
    items: [
      'AI 供应商（Coze 或 OpenAI 兼容服务）：仅在你主动使用 AI 教练且服务已配置供应商密钥时，发送你提交的内容与必要的训练统计片段。',
      '外部内容审核服务：仅当运营方配置了审核地址且你提交的内容通过本地检查时，发送待审核文本。',
      '除上述情形与法律法规要求外，我们不会向第三方出售或共享你的个人信息。',
    ],
    paragraphs: [
      '外部 AI 供应商的数据保留与模型训练策略由其自身条款决定；未配置供应商密钥时，AI 接口只返回降级提示，不发送任何数据。',
    ],
  },
  {
    title: '六、你的权利',
    items: [
      '查询与导出：在档案页导出 JSON 或 CSV 格式的个人数据。',
      '更正资料：修改昵称、签名、头像与密码。',
      '注销账号：在设置页重输密码并确认用户名后，删除账号及相关业务数据、吊销登录令牌。',
      '拒绝个性化训练：可改用词库或限时模式；自适应模型仍会记录必要的训练统计。',
      '删除 AI 会话：在 AI 聊天应用的会话列表中点击删除图标，会同时清除该会话的全部历史消息，操作不可恢复。',
    ],
  },
  {
    title: '七、数据安全',
    items: [
      '密码使用 BCrypt 哈希存储；登录失败 5 次后临时锁定 15 分钟。',
      '服务间内部接口不对外暴露，网关对内部路径统一拒绝。',
      '上传文件受扩展名、类型、大小与路径安全校验。',
      '后台操作日志对密码、令牌等敏感字段脱敏。',
    ],
  },
  {
    title: '八、未成年人',
    paragraphs: [
      '如你未满 18 周岁，请在监护人指导下使用本服务；监护人如发现未成年人信息被不当收集，可通过站内消息联系我们处理。',
    ],
  },
  {
    title: '九、政策更新',
    paragraphs: ['本政策可能随功能与法规变化更新，更新后在页面公示生效日期。'],
  },
  {
    title: '十、联系我们',
    paragraphs: ['如对本政策或个人信息处理有疑问，请通过站内消息（消息中心）联系管理员。'],
  },
];

function SectionList({ sections }: { sections: LegalSection[] }) {
  return (
    <>
      {sections.map((section) => (
        <section key={section.title} className="border-t border-border pt-8">
          <h2 className="display-serif text-[19px] tracking-[0.01em]">{section.title}</h2>
          {section.paragraphs?.map((paragraph) => (
            <p key={paragraph} className="mt-4 text-[13.5px] leading-[2] text-muted-foreground">
              {paragraph}
            </p>
          ))}
          {section.items ? (
            <ul className="mt-4 space-y-2.5 text-[13.5px] leading-[1.9] text-muted-foreground">
              {section.items.map((item) => (
                <li key={item} className="flex gap-3">
                  <span className="mt-[11px] h-[4px] w-[4px] shrink-0 rounded-full bg-accent" aria-hidden />
                  <span>{item}</span>
                </li>
              ))}
            </ul>
          ) : null}
        </section>
      ))}
    </>
  );
}

export default function LegalPage() {
  const { pathname } = useLocation();
  const isPrivacy = pathname.startsWith('/legal/privacy');
  const title = isPrivacy ? '隐私政策' : '用户协议';
  const eyebrow = isPrivacy ? 'legal · privacy' : 'legal · terms';
  const summary = isPrivacy
    ? '这份政策说明键域收集哪些信息、如何使用与保留，以及你可以如何导出、更正与删除。'
    : '这份协议说明键域的服务范围、账号规则、内容责任与使用边界。';

  return (
    <article className="container max-w-3xl py-14">
      <p className="section-eyebrow">{eyebrow}</p>
      <h1 className="mt-6 display-serif text-[clamp(2rem,4vw,2.8rem)] leading-[1.12]">{title}</h1>
      <p className="mt-5 text-[13.5px] leading-[2] text-muted-foreground">{summary}</p>
      <p className="mt-3 label-mono text-[12px] text-ink-tertiary">版本 v1 · 生效日期 2026-12-11</p>

      <div className="mt-10 space-y-8">
        <SectionList sections={isPrivacy ? PRIVACY_SECTIONS : TERMS_SECTIONS} />
      </div>

      <div className="mt-12 flex flex-wrap items-center gap-4 border-t border-border pt-8 text-[12.5px]">
        <Link
          to={isPrivacy ? '/legal/terms' : '/legal/privacy'}
          className="text-foreground underline decoration-accent decoration-2 underline-offset-4 hover:text-accent"
        >
          查看{isPrivacy ? '用户协议' : '隐私政策'}
        </Link>
        <Link to="/" className="text-muted-foreground transition-colors hover:text-foreground">
          返回工作台
        </Link>
      </div>
    </article>
  );
}
