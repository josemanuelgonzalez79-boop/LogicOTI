package com.icap.logicoti.config;

import com.icap.logicoti.auth.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.List;

@Configuration
public class SecurityConfig {

    private static final String ADMIN_ROLE = "ADMIN";
    private static final String OPERATOR_ROLE = "OPERATOR";
    private static final String MONITORING_ROLE = "MONITORING";

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) {

        http
                .cors(Customizer.withDefaults())
// Esta API es stateless y utiliza JWT exclusivamente mediante
// Authorization: Bearer <token>. No utiliza cookies ni sesiones
// para autenticación, por lo que CSRF se deshabilita intencionalmente.
                .csrf(csrf -> csrf.disable())

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(exception -> exception

                        // No se mandó token o el token no es válido.
                        .authenticationEntryPoint(
                                (request, response, authenticationException) ->
                                        response.sendError(
                                                HttpServletResponse.SC_UNAUTHORIZED,
                                                "Se requiere un token válido."
                                        )
                        )

                        // El usuario inició sesión, pero su rol no tiene permiso.
                        .accessDeniedHandler(
                                (request, response, accessDeniedException) ->
                                        response.sendError(
                                                HttpServletResponse.SC_FORBIDDEN,
                                                "El usuario no tiene permiso para realizar esta operación."
                                        )
                        )
                )

                .authorizeHttpRequests(auth -> auth

                        // Permite que Spring entregue correctamente los errores.
                        .dispatcherTypeMatchers(
                                DispatcherType.ERROR,
                                DispatcherType.FORWARD
                        ).permitAll()

                        // Solicitudes previas del navegador.
                        .requestMatchers(
                                HttpMethod.OPTIONS,
                                "/**"
                        ).permitAll()

                        // Inicio de sesión.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/login",
                                "/api/auth/2fa/verify"
                        ).permitAll()

                        // Cada usuario autenticado administra su propio segundo factor.
                        .requestMatchers(
                                "/api/auth/2fa/status",
                                "/api/auth/2fa/setup",
                                "/api/auth/2fa/confirm",
                                "/api/auth/2fa/disable"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        // Conexión inicial de WebSocket.
                        // El JWT se valida después en el CONNECT de STOMP.
                        .requestMatchers(
                                "/ws",
                                "/ws/**"
                        ).permitAll()

                        // Estado básico para comprobar que el servidor está vivo.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/**"
                        ).permitAll()

                        // Acceso temporal y firmado a la cámara de una alerta.
                        // No concede una sesión ni acceso al catálogo completo.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/camera-alerts/view"
                        ).permitAll()

                        // Administración de usuarios.
                        .requestMatchers(
                                "/api/users",
                                "/api/users/**"
                        ).hasRole(ADMIN_ROLE)

                        // Endpoints de diagnóstico.
                        .requestMatchers(
                                "/api/realtime/status",
                                "/api/plc/test"
                        ).hasRole(ADMIN_ROLE)

                        // Control de luces y minisplits.
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/devices/*/command"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE
                        )

                        // Armado y desarmado manual de la alarma.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/security/arm",
                                "/api/security/disarm",
                                "/api/security/zones/arm",
                                "/api/security/zones/disarm",
                                "/api/sensor-diagnostics",
                                "/api/sensor-diagnostics/*/cancel"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE
                        )

                        // Omitir un sensor debilita la protección y queda sólo para ADMIN.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/security/bypasses"
                        ).hasRole(ADMIN_ROLE)

                        // El precheck por zonas no modifica el estado.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/security/zones/precheck"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/security/bypasses/*"
                        ).hasRole(ADMIN_ROLE)

                        // La configuración de horarios queda solo para ADMIN.
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/security/schedules"
                        ).hasRole(ADMIN_ROLE)

                        // Cada usuario puede activar o desactivar avisos en sus dispositivos.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/notifications/push/subscriptions",
                                "/api/notifications/push/test"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        // Todo el personal operativo puede reconocer y documentar alarmas.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/alarms/*/acknowledgement",
                                "/api/alarms/*/comments",
                                "/api/security/zones/*/acknowledgement"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/notifications/push/subscriptions"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        // La bitácora de entregas puede contener detalle operativo.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/notifications/push/deliveries"
                        ).hasRole(ADMIN_ROLE)

                        // La política de eliminación de históricos es exclusiva de ADMIN.
                        .requestMatchers(
                                "/api/history/retention",
                                "/api/history/retention/**"
                        ).hasRole(ADMIN_ROLE)

                        // La consulta y reproducción histórica están disponibles
                        // para todo el personal autenticado.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/cameras/*/recordings/search",
                                "/api/cameras/*/recordings/playback"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        // El movimiento físico requiere un rol operativo.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/cameras/*/ptz/move"
                        ).hasAnyRole(ADMIN_ROLE, OPERATOR_ROLE)

                        // Consultas del edificio, oficinas, PLC, etc.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/**"
                        ).hasAnyRole(
                                ADMIN_ROLE,
                                OPERATOR_ROLE,
                                MONITORING_ROLE
                        )

                        // Cualquier operación no contemplada queda solo para ADMIN.
                        .anyRequest().hasRole(ADMIN_ROLE)
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                )

                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable());

        return http.build();
    }


}
