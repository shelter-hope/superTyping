// 高级配置：只读展示 system_params 中的遗留规则项，并指引到真正生效的配置入口
import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { adminGetRules, type AdminRuleKey } from '@/services/admin';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Loader2, MoveRight } from 'lucide-react';
import { useToast } from '@/hooks/use-toast';
import { useAuth } from '@/contexts/AuthContext';
import { canAccessAdminTab, type AdminTabId } from '@/features/admin/adminDomains';

interface LegacyRule {
  key: AdminRuleKey;
  title: string;
  hint: string;
  targetTab?: 'rules' | 'monsters';
  targetLabel?: string;
}

const RULES: LegacyRule[] = [
  {
    key: 'character-rules',
    title: '字符生成规则（遗留）',
    hint: '已废弃：字符类型由玩家在准备页自选并保存为个人配置，后台无写入入口。',
  },
  {
    key: 'movement-rules',
    title: '移动规则（遗留）',
    hint: '已废弃：速度与长度边界实际读取怪物公共配置。',
    targetTab: 'monsters',
    targetLabel: '去怪物配置',
  },
  {
    key: 'difficulty-params',
    title: '难度参数（遗留）',
    hint: '已废弃：自适应难度实际读取「规则引擎」中发布生效的难度规则版本。',
    targetTab: 'rules',
    targetLabel: '去规则引擎',
  },
];

type Drafts = Record<AdminRuleKey, string>;

const EMPTY_DRAFTS: Drafts = { 'character-rules': '', 'movement-rules': '', 'difficulty-params': '' };

export default function AdvancedConfigManagement() {
  const [drafts, setDrafts] = useState<Drafts>(EMPTY_DRAFTS);
  const [loading, setLoading] = useState(true);
  const { toast } = useToast();
  const { user } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    loadAll();
  }, []);

  async function loadAll() {
    setLoading(true);
    try {
      const rules = await Promise.all(RULES.map((r) => adminGetRules(r.key)));
      const next = { ...EMPTY_DRAFTS };
      RULES.forEach((r, i) => {
        next[r.key] = JSON.stringify(rules[i], null, 2);
      });
      setDrafts(next);
    } catch (e) {
      toast({ title: '加载配置失败', description: e instanceof Error ? e.message : '未知错误', variant: 'destructive' });
    } finally {
      setLoading(false);
    }
  }

  if (loading) {
    return (
      <div className="flex justify-center py-12">
        <Loader2 className="w-8 h-8 animate-spin text-primary" />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <Alert>
        <AlertTitle>本页规则项已废弃，仅作历史值核对</AlertTitle>
        <AlertDescription>
          玩法不再读取这些 system_params 值，写入接口已关闭。请按下方各项提示到对应页面调整配置。
        </AlertDescription>
      </Alert>

      <div className="grid gap-4 lg:grid-cols-3">
        {RULES.map((r) => (
          <Card key={r.key}>
            <CardHeader>
              <CardTitle className="text-base">{r.title}</CardTitle>
              <CardDescription className="text-xs">{r.hint}</CardDescription>
            </CardHeader>
            <CardContent className="space-y-3">
              <Textarea
                className="font-mono text-xs min-h-[180px]"
                value={drafts[r.key]}
                readOnly
                aria-label={`${r.title} 历史值`}
              />
              {r.targetTab ? (
                canAccessAdminTab(user?.role, r.targetTab as AdminTabId) ? (
                  <Button size="sm" variant="outline" onClick={() => navigate(`/admin?tab=${r.targetTab}`)}>
                    <MoveRight className="w-4 h-4 mr-1" />
                    {r.targetLabel}
                  </Button>
                ) : (
                  <p className="text-xs text-muted-foreground">需要内容运营权限才能修改，请联系管理员。</p>
                )
              ) : null}
            </CardContent>
          </Card>
        ))}
      </div>
    </div>
  );
}
