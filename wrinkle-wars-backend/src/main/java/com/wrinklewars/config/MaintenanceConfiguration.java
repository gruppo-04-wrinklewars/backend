package com.wrinklewars.config;
import com.wrinklewars.controllers.*;
import com.wrinklewars.services.MaintenanceService;
import jakarta.servlet.http.*;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
/**
 * Registers a request interceptor that restricts selected write operations during scheduled maintenance.
 */
@Configuration
public class MaintenanceConfiguration implements WebMvcConfigurer {
    private final MaintenanceService maintenance;
    public MaintenanceConfiguration(MaintenanceService maintenance){this.maintenance=maintenance;}
    /**
     * Determines whether an HTTP operation is restricted during maintenance; read requests and designated cancellation operations remain available.
     */
    public static boolean blocked(Class<?> type,String method,String name){
        if(Set.of("GET","HEAD","OPTIONS").contains(method))return false;
        if(type==GameController.class)return !name.equals("validate");
        if(type==ShopController.class)return true;
        if(type==SocialController.class)return !(name.startsWith("cancel")||name.startsWith("reject")||name.startsWith("decline"));
        return false;
    }
    /**
     * Registers the maintenance guard for API requests.
     */
    @Override public void addInterceptors(InterceptorRegistry registry){registry.addInterceptor(new HandlerInterceptor(){
        @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler){
            if(handler instanceof HandlerMethod h&&blocked(h.getBeanType(),request.getMethod(),h.getMethod().getName()))maintenance.requireAvailable();
            return true;
        }
    }).addPathPatterns("/api/**");}
}
