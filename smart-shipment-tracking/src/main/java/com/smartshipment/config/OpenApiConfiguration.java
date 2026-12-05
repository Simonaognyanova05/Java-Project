package com.smartshipment.config;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MapSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenAPI shipmentOpenApi() {
        var components = new Components().addSchemas("ApiError", errorSchema())
                .addResponses("BadRequest", errorResponse(400, "Bad Request", "Request validation failed."))
                .addResponses("Unauthorized", errorResponse(401, "Unauthorized", "Administrator login required."))
                .addResponses("Forbidden", errorResponse(403, "Forbidden", "Access denied. Reload the page and try again."))
                .addResponses("NotFound", errorResponse(404, "Not Found", "Requested record was not found."))
                .addResponses("Conflict", errorResponse(409, "Conflict", "The operation conflicts with current data or business rules."))
                .addResponses("InternalServerError", errorResponse(500, "Internal Server Error", "An unexpected error occurred."));

        var info = new Info().title("Smart Shipment Tracking API").version("0.0.1-SNAPSHOT")
                .description("""
                        Manage customers, staff, vehicles, trips, and shipments.
                        Assignments reserve capacity and require the shipment's current version.
                        Statuses: CREATED -> ACCEPTED -> LOADED -> IN_TRANSIT -> DELIVERED.
                        Loading has service logic; its HTTP route is still pending.
                        Management endpoints require an admin session. Public tracking does not require login.
                        Log in through the frontend; writes also require the X-XSRF-TOKEN header.
                        Status requests supply an active employee ID.
                        """);
        return new OpenAPI().info(info).components(components);
    }

    @Bean
    OperationCustomizer apiResponses() {
        return (operation, method) -> {
            var responses = operation.getResponses();
            responses.putIfAbsent("400", reference("BadRequest"));
            responses.putIfAbsent("500", reference("InternalServerError"));
            String packageName = method.getBeanType().getPackageName();
            if (!packageName.startsWith("com.smartshipment.tracking.") && !packageName.startsWith("com.smartshipment.security")) {
                responses.putIfAbsent("401", reference("Unauthorized"));
                responses.putIfAbsent("403", reference("Forbidden"));
            }

            boolean hasPathParameter = Arrays.stream(method.getMethodParameters())
                    .anyMatch(parameter -> parameter.hasParameterAnnotation(PathVariable.class));
            if (hasPathParameter) {
                responses.putIfAbsent("404", reference("NotFound"));
            }
            boolean mutation = method.hasMethodAnnotation(PostMapping.class) || method.hasMethodAnnotation(PutMapping.class)
                    || method.hasMethodAnnotation(PatchMapping.class) || method.hasMethodAnnotation(DeleteMapping.class);
            if (mutation) {
                responses.putIfAbsent("409", reference("Conflict"));
            }
            if (responses.containsKey("201")) {
                responses.get("201").addHeaderObject("Location", new Header()
                        .description("URL of the created record.").schema(new StringSchema()));
            }
            return operation;
        };
    }

    private ObjectSchema errorSchema() {
        var error = new ObjectSchema();
        error.addProperty("type", new StringSchema().example("about:blank")
                .description("Problem type URI; defaults to about:blank."));
        error.addProperty("title", new StringSchema().example("Bad Request"));
        error.addProperty("status", new IntegerSchema().example(400));
        error.addProperty("detail", new StringSchema().example("Request validation failed."));
        error.addProperty("instance", new StringSchema().example("/api/shipments"));
        error.addProperty("errors", new MapSchema().additionalProperties(new StringSchema())
                .description("Validation messages by field or parameter name."));
        error.setRequired(List.of("title", "status", "detail", "instance"));
        return error;
    }

    private ApiResponse reference(String name) {
        return new ApiResponse().$ref("#/components/responses/" + name);
    }

    private ApiResponse errorResponse(int status, String title, String detail) {
        var example = Map.of("type", "about:blank", "title", title, "status", status,
                "detail", detail, "instance", "/api/shipments");
        var mediaType = new io.swagger.v3.oas.models.media.MediaType()
                .schema(new Schema<>().$ref("#/components/schemas/ApiError"))
                .example(example);
        var content = new Content().addMediaType(MediaType.APPLICATION_PROBLEM_JSON_VALUE, mediaType);
        return new ApiResponse().description(detail).content(content);
    }
}
