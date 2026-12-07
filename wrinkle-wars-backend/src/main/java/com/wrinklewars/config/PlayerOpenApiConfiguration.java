package com.wrinklewars.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documents the established error/status contract while preserving generated success DTO schemas. */
@Configuration
public class PlayerOpenApiConfiguration {
    private static final Map<Integer,String> ERRORS=Map.ofEntries(Map.entry(400,"Invalid request"),Map.entry(401,"Authentication required or session revoked"),
        Map.entry(403,"Forbidden operation or invalid CSRF token"),Map.entry(404,"Resource not found"),Map.entry(405,"Method not allowed"),Map.entry(406,"Response format unavailable"),
        Map.entry(409,"Conflict with game or account state"),Map.entry(413,"Upload too large"),Map.entry(415,"Unsupported request media type"),Map.entry(429,"Request limit exceeded"),Map.entry(503,"Service temporarily unavailable"));
    @Bean OpenApiCustomizer playerErrors() {return api -> {
        if(api.getComponents()==null)api.setComponents(new Components());
        var problem=new ObjectSchema().description("Problem detail; detail is a safe Italian message. Instance is optional.")
            .addProperty("type",new StringSchema().example("about:blank"))
            .addProperty("title",new StringSchema().example("Bad Request"))
            .addProperty("status",new IntegerSchema().example(400))
            .addProperty("detail",new StringSchema().example("Dati della richiesta non validi"))
            .addProperty("instance",new StringSchema().example("/api/profile"));
        problem.setRequired(java.util.List.of("type","title","status","detail"));
        api.getComponents().addSchemas("ApiProblem",problem);
        // The JSON creator accepts Object solely to reject non-boolean inputs explicitly.
        // Document the public wire contract, not the creator parameter's Java type.
        var login=api.getComponents().getSchemas().get("LoginRequest");
        if(login!=null) {
            var remember=new io.swagger.v3.oas.models.media.BooleanSchema();
            remember.setDefault(false);
            remember.setDescription("Optional player-device opt-in for at most 30 days; omitted or null means false; ignored for staff");
            login.addProperty("rememberMe",remember);
            if(login.getRequired()!=null) {
                var required=new java.util.ArrayList<>(login.getRequired());
                required.remove("rememberMe");
                login.setRequired(required);
            }
        }
        var rules=api.getComponents().getSchemas().get("GameRules");
        if(rules!=null&&rules.getProperties()!=null) {
            Schema<?> limits=(Schema<?>)rules.getProperties().get("rarityLimits");
            if(limits!=null) {
                var value=new IntegerSchema(); value.setNullable(true);
                if(api.getOpenapi()!=null&&api.getOpenapi().startsWith("3.1"))value.setTypes(java.util.Set.of("integer","null"));
                limits.setAdditionalProperties(value);
            }
        }
        if(api.getPaths()==null)return;
        api.getPaths().forEach((path,item)->{
            if(!path.startsWith("/api/"))return;
            // Correct existing documented errors, including controller-advice defaults.
            item.readOperations().forEach(op->{if(op.getResponses()!=null) {
                for(int status:ERRORS.keySet())if(op.getResponses().containsKey(Integer.toString(status)))error(op,status);
                error(op,405); error(op,406);
                var empty=op.getResponses().get("204");if(empty!=null)empty.setContent(null);
                var unchanged=op.getResponses().get("304");if(unchanged!=null)unchanged.setContent(null);
            }});
            for(Operation op:java.util.Arrays.asList(item.getPost(),item.getPut(),item.getPatch(),item.getDelete()))if(op!=null&&op.getRequestBody()!=null)error(op,415);
        });
        add(api.getPaths().get("/api/profile"),"get",401,403);
        add(api.getPaths().get("/api/profile"),"patch",400,401,403,409);
        add(api.getPaths().get("/api/profile"),"delete",400,401,403,409);
        for(String path:java.util.List.of("/api/profile/stats","/api/credits","/api/streak","/api/dashboard","/api/privacy/cookies","/api/privacy/consents","/api/battles/history","/api/matches","/api/auth/me","/api/inventory/packs","/api/collection","/api/shop/collection","/api/decks","/api/my-decks","/api/challenges","/api/trades","/api/notifications","/api/notifications/unread-count"))add(api.getPaths().get(path),"get",401,403);
        for(String path:java.util.List.of("/api/battles/history","/api/matches","/api/trades"))add(api.getPaths().get(path),"get",400);
        for(String path:java.util.List.of("/api/matches/{id}","/api/challenges/{id}/progress"))add(api.getPaths().get(path),"get",400,401,403,404,409);
        for(String path:java.util.List.of("/api/challenges/{id}","/api/trades/{id}","/api/users/{id}/tradable-cards","/api/support/messages/{id}/replies","/api/decks/{id}"))add(api.getPaths().get(path),"get",400,401,403,404);
        add(api.getPaths().get("/api/cards/{id}"),"get",400,404);
        add(api.getPaths().get("/api/support/messages"),"get",401,403);
        add(api.getPaths().get("/api/support/messages"),"post",400,401,403,429);
        add(api.getPaths().get("/api/privacy/cookies"),"put",400,401,403,409);
        add(api.getPaths().get("/api/auth/register"),"post",400,403,409);
        add(api.getPaths().get("/api/auth/login"),"post",400,401,403);
        add(api.getPaths().get("/api/auth/logout"),"post",403);
        add(api.getPaths().get("/api/users"),"get",401,403);
        add(api.getPaths().get("/api/users/{id}"),"get",400,401,403,404,409);
        add(api.getPaths().get("/api/users/{id}/avatar"),"get",400,401,403,404);
        add(api.getPaths().get("/api/profile/avatar"),"get",401,403,404);
        add(api.getPaths().get("/api/profile/avatar"),"post",400,401,403,409,413,415);
        add(api.getPaths().get("/api/profile/avatar"),"delete",401,403,409);
        add(api.getPaths().get("/api/auth/forgot-password"),"post",400,403,429);
        add(api.getPaths().get("/api/auth/reset-password"),"post",400,403,429);
        add(api.getPaths().get("/api/auth/staff/activate"),"post",400,401,403,409);
        add(api.getPaths().get("/api/profile/password"),"put",400,401,403,409);
        add(api.getPaths().get("/api/profile/deactivate"),"post",401,403,409);
        for(String path:java.util.List.of("/api/trades","/api/trades/{id}/accept","/api/challenges","/api/challenges/automatic","/api/challenges/{id}/accept","/api/packs/{id}/buy","/api/shop/purchase","/api/inventory/packs/{id}/open","/api/decks"))add(api.getPaths().get(path),"post",400,401,403,404,409,503);
        add(api.getPaths().get("/api/decks/validate"),"post",400,401,403,409);
        add(api.getPaths().get("/api/cards"),"get",400);
        for(String path:java.util.List.of("/api/images/cards/{id}","/api/images/packs/{id}"))add(api.getPaths().get(path),"get",400,404);
        for(String path:java.util.List.of("/api/backoffice/catalog/{kind}/{id}/image","/api/backoffice/packs/{id}/image")){
            add(api.getPaths().get(path),"put",400,401,403,404,409,413,415,503);
            add(api.getPaths().get(path),"delete",400,401,403,404,409);
        }
        for(String verb:java.util.List.of("put","patch","delete"))add(api.getPaths().get("/api/decks/{id}"),verb,400,401,403,404,409,503);
        for(String path:java.util.List.of("/api/trades/{id}/reject","/api/trades/{id}/decline","/api/trades/{id}/cancel","/api/challenges/{id}/reject","/api/challenges/{id}/decline","/api/challenges/{id}/cancel"))add(api.getPaths().get(path),"post",400,401,403,404,409);
        add(api.getPaths().get("/api/backoffice/maintenance"),"put",400,401,403,409);
        add(api.getPaths().get("/api/backoffice/maintenance"),"delete",401,403,409);
        for(String path:java.util.List.of("/api/backoffice/me","/api/backoffice/dashboard","/api/backoffice/tables","/api/backoffice/data/{table}","/api/backoffice/tickets","/api/backoffice/tickets/page","/api/backoffice/audit","/api/backoffice/audit/page","/api/backoffice/audit/export","/api/backoffice/export/{table}"))add(api.getPaths().get(path),"get",400,401,403,404);
        for(String path:java.util.List.of("/api/backoffice/users/{id}/role","/api/backoffice/users/{id}/credits","/api/backoffice/users/{id}/active","/api/backoffice/catalog/{kind}/{id}","/api/backoffice/packs/{id}","/api/backoffice/publications/{id}"))add(api.getPaths().get(path),"put",400,401,403,404,409);
        for(String path:java.util.List.of("/api/backoffice/users/{id}/gift","/api/backoffice/catalog/{kind}","/api/backoffice/packs","/api/backoffice/publications","/api/backoffice/tickets/{id}/reply"))add(api.getPaths().get(path),"post",400,401,403,404,409);
        add(api.getPaths().get("/api/backoffice/tickets/{id}/status"),"patch",400,401,403,404,409);
        for(String path:java.util.List.of("/api/backoffice/users/{id}","/api/backoffice/publications/{id}"))add(api.getPaths().get(path),"delete",401,403,404,409);
        forbiddenWrite(api.getPaths().get("/api/backoffice/data/{table}"),"post");
        forbiddenWrite(api.getPaths().get("/api/backoffice/data/{table}/{id}"),"put");
        forbiddenWrite(api.getPaths().get("/api/backoffice/data/{table}/{id}"),"delete");
    };}
    private static void forbiddenWrite(PathItem item,String verb) {
        if(item==null)return; Operation op=switch(verb){case "post"->item.getPost();case "put"->item.getPut();case "delete"->item.getDelete();default->null;};
        if(op==null)return;
        if(op.getResponses()!=null)op.getResponses().keySet().removeIf(k->k.startsWith("2"));
        for(int code:new int[]{400,401,403})error(op,code);
        op.setDescription("Generic writes are forbidden. Use the dedicated administrative operations.");
    }
    private static void add(PathItem item,String verb,int... statuses) {
        if(item==null)return;
        Operation op=switch(verb){case "get"->item.getGet();case "post"->item.getPost();case "put"->item.getPut();case "patch"->item.getPatch();case "delete"->item.getDelete();default->null;};
        if(op!=null)for(int status:statuses)error(op,status);
    }
    private static void error(Operation op,int status) {
        if(op.getResponses()==null)op.setResponses(new ApiResponses());
        String code=Integer.toString(status);ApiResponse response=op.getResponses().get(code);
        if(response==null)response=new ApiResponse().description(ERRORS.get(status));
        response.setContent(new Content().addMediaType("application/problem+json",new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiProblem"))));
        op.getResponses().addApiResponse(code,response);
    }
}
