package com.ecops.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import com.ecops.entity.SysRole;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 拦截器与白名单配置。
 * <p>默认 header 为 {@code satoken}；白名单包含登录/注册、健康检查、支付宝回调与游客前台商品接口。</p>
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    /** 无需登录即可访问的白名单 */
    public static final String[] WHITE_LIST = {
            "/api/auth/login",
            "/api/auth/register",
            "/api/common/health",
            "/api/callback/alipay/notify",
            "/api/portal/products",
            "/api/portal/products/**",
            "/api/portal/categories"
    };

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> {
            SaRouter.match("/api/**")
                    .notMatch(WHITE_LIST)
                    .check(r -> StpUtil.checkLogin());

            String path = SaHolder.getRequest().getRequestPath();
            if (isAdminOnlyPath(path)) {
                StpUtil.checkRole(SysRole.ROLE_ADMIN);
            } else if (isAdminOrOperatorPath(path)) {
                if (!StpUtil.hasRole(SysRole.ROLE_ADMIN)
                        && !StpUtil.hasRole(SysRole.ROLE_OPERATOR)) {
                    // 无 ADMIN / OPERATOR 角色时抛出 NotRoleException，由全局异常处理器返回 403
                    StpUtil.checkRole(SysRole.ROLE_ADMIN);
                }
            }
        })).addPathPatterns("/**");
    }

    private boolean isAdminOnlyPath(String path) {
        return matchesPrefix(path, "/api/admin/users")
                || matchesPrefix(path, "/api/admin/roles")
                || matchesPrefix(path, "/api/admin/menus");
    }

    private boolean isAdminOrOperatorPath(String path) {
        return matchesPrefix(path, "/api/admin")
                || matchesPrefix(path, "/api/agent");
    }

    private boolean matchesPrefix(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
