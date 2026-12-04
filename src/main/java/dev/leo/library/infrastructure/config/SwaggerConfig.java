package dev.leo.library.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    private static final String BEARER = "bearerAuth";
    private static final String COOKIE = "cookieAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Library API")
                        .description("API REST para la gestión de la biblioteca de una universidad o instituto: "
                                + "catálogo (libros, ejemplares, autores, editoriales, categorías, ubicaciones), "
                                + "usuarios con datos académicos (facultades y carreras), préstamos con política por tipo de usuario, "
                                + "multas, reservas, notificaciones, auditoría y reportes. "
                                + "Todos los endpoints, salvo login, refresh-token y logout, requieren JWT.")
                        .version("1.0.0")
                        .contact(new Contact().name("Leo").email("leo@dev.com")))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                                .description("Token de acceso en el encabezado Authorization: Bearer <token>"))
                        .addSecuritySchemes(COOKIE, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name("access_token")
                                .description("Cookie access_token que se establece al iniciar sesión en /auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER))
                .addSecurityItem(new SecurityRequirement().addList(COOKIE));
    }
}