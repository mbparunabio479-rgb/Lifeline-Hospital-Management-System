package com.lifeline.medical.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/css/**", "/js/**", "/ws/**").permitAll()

                .requestMatchers("/admin/**", "/register", "/register/**").hasRole("ADMIN")

                .requestMatchers("/surgeon/**", "/match-patient/**").hasAnyRole("BLOOD_BANK", "ADMIN")

                .requestMatchers("/courier/**", "/complete-mission/**").hasAnyRole("COURIER", "ADMIN")
                .requestMatchers("/dispatcher/**", "/dispatch-mission").hasAnyRole("DISPATCHER", "ADMIN")

                .requestMatchers("/triage/**", "/admit-patient", "/discharge-admission/**", "/assign-bed")
                    .hasAnyRole("RECEPTIONIST", "ADMIN")

                .requestMatchers("/doctor/**").hasAnyRole("DOCTOR", "ADMIN")
                .requestMatchers("/lab/**").hasAnyRole("LAB_TECHNICIAN", "ADMIN")
                .requestMatchers("/pharmacy/**").hasAnyRole("PHARMACIST", "ADMIN")

                .requestMatchers("/billing/**").hasAnyRole("BILLING", "ADMIN")

                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("username")
                .passwordParameter("password")
                .successHandler((request, response, authentication) -> {
                    var authorities = authentication.getAuthorities();
                    for (var authority : authorities) {
                        String role = authority.getAuthority();
                        if (role.equals("ROLE_ADMIN"))         { response.sendRedirect("/admin"); return; }
                        if (role.equals("ROLE_BLOOD_BANK"))    { response.sendRedirect("/surgeon"); return; }
                        if (role.equals("ROLE_COURIER"))       { response.sendRedirect("/courier"); return; }
                        if (role.equals("ROLE_DISPATCHER"))    { response.sendRedirect("/dispatcher"); return; }
                        if (role.equals("ROLE_RECEPTIONIST"))  { response.sendRedirect("/triage"); return; }
                        if (role.equals("ROLE_DOCTOR"))        { response.sendRedirect("/doctor"); return; }
                        if (role.equals("ROLE_LAB_TECHNICIAN")){ response.sendRedirect("/lab"); return; }
                        if (role.equals("ROLE_PHARMACIST"))    { response.sendRedirect("/pharmacy"); return; }
                        if (role.equals("ROLE_BILLING"))       { response.sendRedirect("/billing"); return; }
                    }
                    response.sendRedirect("/");
                })
                .permitAll()
            )

            .csrf(csrf -> csrf.ignoringRequestMatchers("/ws/**"))
            .logout(logout -> logout

                .logoutRequestMatcher(new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/logout", "GET"))
                .logoutSuccessUrl("/login?loggedOut=true")
                .permitAll()
            );

        return http.build();
    }

    @Bean
    @SuppressWarnings("deprecation")
    public PasswordEncoder passwordEncoder() {
        return NoOpPasswordEncoder.getInstance();
    }
}
