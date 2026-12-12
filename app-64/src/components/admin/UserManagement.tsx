// 用户管理组件
import { useState, useEffect } from 'react';
import { adminGetUsers, adminUpdateUserRole, adminUpdateUserStatus, adminUpdateUserProfile, adminDeleteUserGameData } from '@/services/admin';
import type { Profile, UserRole } from '@/types/database';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select';
import { Label } from '@/components/ui/label';
import { useToast } from '@/hooks/use-toast';
import { useAuth } from '@/contexts/AuthContext';
import { isAdminRole, USER_ROLE_LABELS } from '@/features/auth/roles';
import { Search, Edit, Trash2, Shield, ShieldOff, Loader2, Ban, CircleCheck } from 'lucide-react';
import UserAvatar from '@/components/profile/UserAvatar';

export default function UserManagement({ readOnly = false }: { readOnly?: boolean }) {
  const [users, setUsers] = useState<Profile[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize] = useState(20);
  const [searchTerm, setSearchTerm] = useState('');
  const [loading, setLoading] = useState(true);
  const [editingUser, setEditingUser] = useState<Profile | null>(null);
  const [statusFilter, setStatusFilter] = useState<'all' | '1' | '0'>('all');
  const [editForm, setEditForm] = useState({ nickname: '', signature: '', role: 'user' as UserRole });
  const { toast } = useToast();
  // 角色分配只开放给超级管理员；平台管理员可维护资料与状态，但不能提权。
  const { isSuperAdmin } = useAuth();

  useEffect(() => {
    loadUsers();
  }, [page, statusFilter]);

  async function loadUsers() {
    setLoading(true);
    try {
      const result = await adminGetUsers(page, pageSize, searchTerm || undefined, {
        status: statusFilter === 'all' ? undefined : Number(statusFilter),
      });
      setUsers(result.users);
      setTotal(result.total);
    } catch (error) {
      toast({
        title: '加载失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    } finally {
      setLoading(false);
    }
  }

  function handleSearch() {
    setPage(1);
    loadUsers();
  }

  function openEditDialog(user: Profile) {
    setEditingUser(user);
    setEditForm({
      nickname: user.nickname || '',
      signature: user.signature || '',
      role: user.role,
    });
  }

  async function handleUpdateUser() {
    if (!editingUser) return;

    try {
      await adminUpdateUserProfile(editingUser.userId, {
        nickname: editForm.nickname,
        signature: editForm.signature,
      });

      if (editForm.role !== editingUser.role) {
        await adminUpdateUserRole(editingUser.userId, editForm.role);
      }

      toast({
        title: '更新成功',
        description: '用户信息已更新',
      });
      setEditingUser(null);
      loadUsers();
    } catch (error) {
      toast({
        title: '更新失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  async function handleToggleRole(user: Profile) {
    const makeAdmin = !isAdminRole(user.role);
    const newRole: UserRole = makeAdmin ? 'admin' : 'user';
    try {
      await adminUpdateUserRole(user.userId, newRole);
      toast({
        title: '角色已更新',
        description: `用户 ${user.username} 已${makeAdmin ? '设为' : '取消'}管理员`,
      });
      loadUsers();
    } catch (error) {
      toast({
        title: '更新失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  async function handleToggleStatus(user: Profile) {
    const disabled = user.status === 0;
    if (!disabled && !confirm(`确定要禁用用户 ${user.username} 吗？禁用后该账号将无法登录。`)) {
      return;
    }
    try {
      await adminUpdateUserStatus(user.userId, disabled ? 1 : 0);
      toast({
        title: disabled ? '已启用' : '已禁用',
        description: `用户 ${user.username} 已${disabled ? '恢复正常' : '被禁用'}`,
      });
      loadUsers();
    } catch (error) {
      toast({
        title: '操作失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  async function handleClearGameData(user: Profile) {
    try {
      await adminDeleteUserGameData(user.userId);
      toast({
        title: '清空成功',
        description: `用户 ${user.username} 的游戏数据已清空`,
      });
    } catch (error) {
      toast({
        title: '清空失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  const totalPages = Math.ceil(total / pageSize);

  return (
    <Card>
      <CardHeader>
        <CardTitle>用户管理</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        <div className="flex gap-2">
          <Input
            placeholder="搜索用户名或昵称..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && handleSearch()}
          />
          <Select
            value={statusFilter}
            onValueChange={(value) => {
              setPage(1);
              setStatusFilter(value as 'all' | '1' | '0');
            }}
          >
            <SelectTrigger className="w-32">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="all">全部状态</SelectItem>
              <SelectItem value="1">正常</SelectItem>
              <SelectItem value="0">已禁用</SelectItem>
            </SelectContent>
          </Select>
          <Button onClick={handleSearch}>
            <Search className="w-4 h-4 mr-2" />
            搜索
          </Button>
        </div>

        {loading ? (
          <div className="flex justify-center py-8">
            <Loader2 className="w-8 h-8 animate-spin text-primary" />
          </div>
        ) : (
          <>
            <div className="rounded-md border">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>头像</TableHead>
                    <TableHead>用户名</TableHead>
                    <TableHead>昵称</TableHead>
                    <TableHead>角色</TableHead>
                    <TableHead>状态</TableHead>
                    <TableHead>最近登录</TableHead>
                    <TableHead>注册时间</TableHead>
                    <TableHead className="text-right">操作</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {users.map((user) => (
                    <TableRow key={user.userId}>
                      <TableCell>
                        <UserAvatar profile={user} size="sm" />
                      </TableCell>
                      <TableCell className="font-medium">{user.username}</TableCell>
                      <TableCell>{user.nickname || '-'}</TableCell>
                      <TableCell>
                        <span className={isAdminRole(user.role) ? 'text-primary font-medium' : ''}>
                          {USER_ROLE_LABELS[user.role]}
                        </span>
                      </TableCell>
                      <TableCell>
                        {user.status === 0 ? (
                          <span className="text-destructive font-medium">已禁用</span>
                        ) : (
                          <span className="text-muted-foreground">正常</span>
                        )}
                      </TableCell>
                      <TableCell>{user.lastLoginTime ? new Date(user.lastLoginTime).toLocaleString() : '-'}</TableCell>
                      <TableCell>{user.createTime ? new Date(user.createTime).toLocaleDateString() : '-'}</TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-2">
                          {readOnly ? (
                            <span className="text-[12px] text-muted-foreground">只读</span>
                          ) : (
                            <>
                          <Button
                            variant="ghost"
                            size="sm"
                            onClick={() => openEditDialog(user)}
                          >
                            <Edit className="w-4 h-4" />
                          </Button>
                          <Button
                            variant="ghost"
                            size="sm"
                            title={isAdminRole(user.role) ? '取消管理员身份' : '设为超级管理员'}
                            disabled={!isSuperAdmin}
                            onClick={() => handleToggleRole(user)}
                          >
                            {isAdminRole(user.role) ? (
                              <ShieldOff className="w-4 h-4" />
                            ) : (
                              <Shield className="w-4 h-4" />
                            )}
                          </Button>
                          <Button
                            variant="ghost"
                            size="sm"
                            title={user.status === 0 ? '启用账号' : '禁用账号'}
                            disabled={isAdminRole(user.role) && user.status !== 0}
                            onClick={() => handleToggleStatus(user)}
                          >
                            {user.status === 0 ? (
                              <CircleCheck className="w-4 h-4" />
                            ) : (
                              <Ban className="w-4 h-4" />
                            )}
                          </Button>
                          <AlertDialog>
                            <AlertDialogTrigger asChild>
                              <Button variant="ghost" size="sm" title="清空游戏数据">
                                <Trash2 className="w-4 h-4" />
                              </Button>
                            </AlertDialogTrigger>
                            <AlertDialogContent>
                              <AlertDialogHeader>
                                <AlertDialogTitle>清空游戏数据</AlertDialogTitle>
                                <AlertDialogDescription>确定要清空用户 {user.username} 的所有游戏数据吗？此操作不可恢复。</AlertDialogDescription>
                              </AlertDialogHeader>
                              <AlertDialogFooter>
                                <AlertDialogCancel>取消</AlertDialogCancel>
                                <AlertDialogAction onClick={() => void handleClearGameData(user)}>清空</AlertDialogAction>
                              </AlertDialogFooter>
                            </AlertDialogContent>
                          </AlertDialog>
                            </>
                          )}
                        </div>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>

            <div className="flex items-center justify-between">
              <div className="text-sm text-muted-foreground">
                共 {total} 个用户，第 {page} / {totalPages} 页
              </div>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={page === 1}
                  onClick={() => setPage(page - 1)}
                >
                  上一页
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={page === totalPages}
                  onClick={() => setPage(page + 1)}
                >
                  下一页
                </Button>
              </div>
            </div>
          </>
        )}

        <Dialog open={!!editingUser} onOpenChange={() => setEditingUser(null)}>
          <DialogContent>
            <DialogHeader>
              <DialogTitle>编辑用户</DialogTitle>
              <DialogDescription>修改用户的基本信息和角色</DialogDescription>
            </DialogHeader>
            <div className="space-y-4">
              <div className="space-y-2">
                <Label htmlFor="username">用户名（登录账号，不可修改）</Label>
                <Input id="username" value={editingUser?.username ?? ''} disabled />
              </div>
              <div className="space-y-2">
                <Label htmlFor="nickname">昵称</Label>
                <Input
                  id="nickname"
                  value={editForm.nickname}
                  maxLength={50}
                  onChange={(e) => setEditForm({ ...editForm, nickname: e.target.value })}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="signature">个性签名</Label>
                <Input
                  id="signature"
                  value={editForm.signature}
                  maxLength={200}
                  onChange={(e) => setEditForm({ ...editForm, signature: e.target.value })}
                  placeholder="可选"
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="role">角色</Label>
                {isSuperAdmin ? (
                  <Select
                    value={editForm.role}
                    onValueChange={(value) => setEditForm({ ...editForm, role: value as UserRole })}
                  >
                    <SelectTrigger id="role">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="user">{USER_ROLE_LABELS.user}</SelectItem>
                      <SelectItem value="admin">{USER_ROLE_LABELS.admin}</SelectItem>
                      <SelectItem value="platform_admin">{USER_ROLE_LABELS.platform_admin}</SelectItem>
                      <SelectItem value="content_admin">{USER_ROLE_LABELS.content_admin}</SelectItem>
                      <SelectItem value="data_admin">{USER_ROLE_LABELS.data_admin}</SelectItem>
                      <SelectItem value="support">{USER_ROLE_LABELS.support}</SelectItem>
                      <SelectItem value="content_reviewer">{USER_ROLE_LABELS.content_reviewer}</SelectItem>
                    </SelectContent>
                  </Select>
                ) : (
                  <p className="border border-border px-3 py-2 text-sm text-muted-foreground">
                    {USER_ROLE_LABELS[editingUser?.role ?? 'user']}（仅超级管理员可调整角色）
                  </p>
                )}
              </div>
            </div>
            <DialogFooter>
              <Button variant="outline" onClick={() => setEditingUser(null)}>
                取消
              </Button>
              <Button onClick={handleUpdateUser}>保存</Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </CardContent>
    </Card>
  );
}
