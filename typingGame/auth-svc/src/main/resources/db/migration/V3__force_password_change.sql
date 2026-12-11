-- 首次登录强制改密：凭证表增加标记，并把仍在使用种子默认口令的账号置为需改密。
-- 种子账号见 typing_game_user.V1__init.sql（admin/admin123、test/test123），
-- 只按已知默认哈希匹配，已自行改过密码的账号不会被误标记。
--
-- 回滚：ALTER TABLE auth_credential DROP COLUMN must_change_password;
-- 兼容性：旧版本服务忽略该列即可运行；新版本对缺失 claim 的旧令牌按 false 处理，
--         因此滚动升级期间已签发令牌不会被误锁。
ALTER TABLE auth_credential
    ADD COLUMN must_change_password TINYINT(1) NOT NULL DEFAULT 0
        COMMENT '1=首次登录或仍使用默认口令，必须先修改密码' AFTER status;

UPDATE auth_credential
SET must_change_password = 1
WHERE password_hash IN (
    '$2a$10$ErIkTsllHveFnbk9lyrjsuzfvEJX0SpFtIfDp/BEJgCgDxKxsfP/u',
    '$2a$10$WhFNEMcnX8WkaxtDFrJICuEXesfhIj8WKAKhf0XU5wnz1r4Hzr9xS'
);
