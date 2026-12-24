package com.uit.backend_cinema.common.sercurity;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // Bật tính năng phân quyền nhanh cho từng hàm bằng @PreAuthorize
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;
    private final CustomAuthenticationEntryPoint authenticationEntryPoint;
    private final CustomAccessDeniedHandler accessDeniedHandler;

    @Value("${CORS_ALLOWED_ORIGINS:https://mhoang26ct.online,http://localhost:5173}")
    private List<String> allowedOrigins;

    // Inject service vào
    public SecurityConfig(JwtAuthenticationFilter jwtAuthFilter, 
                          UserDetailsService userDetailsService,
                          CustomAuthenticationEntryPoint authenticationEntryPoint,
                          CustomAccessDeniedHandler accessDeniedHandler) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.userDetailsService = userDetailsService;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authenticationProvider = new DaoAuthenticationProvider();
        authenticationProvider.setUserDetailsService(userDetailsService);
        authenticationProvider.setPasswordEncoder(passwordEncoder());
        return authenticationProvider;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // Chịu trách nhiệm gọi provider để xử lý yêu cầu đăng nhập
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Tắt CSRF (Cross-Site Request Forgery) vì chúng ta dùng JWT (Stateless), không dùng Cookie
                .csrf(AbstractHttpConfigurer::disable)

                // CORS cho các origin frontend được cho phép
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // Phân quyền cho từng URL cụ thể
                .authorizeHttpRequests(auth -> auth
                        // Khu vực công cộng: Ai cũng vào được (Đăng nhập, Đăng ký, Quên mật khẩu)
                        .requestMatchers("/api/v1/auth/change-password").authenticated() // Yêu cầu JWT hợp lệ
                        .requestMatchers("/api/v1/auth/**").permitAll()

                        // Cho phép truy cập Swagger UI tài liệu API
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()

                        // Khu vực công cộng: Khách vãng lai có thể xem danh sách phim
                        .requestMatchers("/api/v1/public/**").permitAll()

                        // Cho phép truy cập route báo lỗi nội bộ của Spring Boot (để tránh bị 403 giả)
                        .requestMatchers("/error").permitAll()

                        // Các API yêu cầu đăng nhập chung (bất kể role nào: USER, STAFF, ADMIN)
                        .requestMatchers(
                                "/api/v1/users/me",
                                "/api/v1/users/me/bookings",
                                "/api/v1/bookings/**",
                                "/api/v1/seats/**",
                                "/api/v1/comments/**",
                                "/api/v1/foods/**",
                                "/api/v1/vouchers/**"
                        ).authenticated()

                        // Khu vực nhân viên: Chỉ nhân viên và admin mới được thực hiện các tính năng soát vé
                        .requestMatchers("/api/v1/staff/**").hasAnyRole("STAFF", "ADMIN")

                        // Khu vực cấm: Chỉ ADMIN mới được vào Quản lý phim (Thêm/Sửa/Xóa)
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")

                        // Chặn tất cả các request còn lại không nằm trong các nhóm trên
                        .anyRequest().denyAll()
                )

                // Cấu hình custom exception handler để trả về chuẩn ErrorResponse
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(authenticationEntryPoint) // Xử lý lỗi 401
                        .accessDeniedHandler(accessDeniedHandler)           // Xử lý lỗi 403
                )

                // Khai báo hệ thống không lưu trạng thái đăng nhập (Stateless)
                // Mỗi lần gọi API là 1 lần phải trình JWT ra
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // Chỉ định provider
                .authenticationProvider(authenticationProvider())

                // Thêm 1 lớp filter request ở phía trước
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // CẤU HÌNH CORS (Cross-Origin Resource Sharing)
    // CORS_ALLOWED_ORIGINS là danh sách origin phân cách bằng dấu phẩy, không gồm path.
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        // JWT được gửi qua Authorization, không dùng cookie xác thực cross-origin.
        configuration.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration); // Áp dụng luật này cho toàn bộ API
        return source;
    }
}
