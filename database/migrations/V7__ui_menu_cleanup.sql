-- V7: 收紧侧边栏重复首页入口（保留 /dashboard 路由及权限），并将开发演示 admin 昵称改为虚构业务姓名
UPDATE sys_menu SET visible = '1' WHERE menu_id = 2000000000000000100;
UPDATE sys_user SET nick_name = '陈管理员' WHERE user_id = 1761100000000000001 AND user_name = 'admin';
