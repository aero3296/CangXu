-- V7: 收紧侧边栏重复首页入口（保留 /dashboard 路由及权限）
UPDATE sys_menu SET visible = '1' WHERE menu_id = 2000000000000000100;
