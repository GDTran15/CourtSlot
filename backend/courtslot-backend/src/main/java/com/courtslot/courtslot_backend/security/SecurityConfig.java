package com.courtslot.courtslot_backend.security;


import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {



    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
      http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
              .csrf(AbstractHttpConfigurer::disable)
              .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                      new BearerTokenAuthenticationEntryPoint(),
                      PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
                .authorizeHttpRequests(auth ->
                        auth.requestMatchers("/api/v1/auth/me").authenticated()
                            .requestMatchers("/api/v1/auth/**").permitAll()
                                .requestMatchers(HttpMethod.GET,"/api/v1/court/facility/{facilityId}").permitAll()
                                .requestMatchers(HttpMethod.GET,"/api/v1/court/{id}").permitAll()
                                .requestMatchers(HttpMethod.POST,"/api/v1/court/facility/{facilityId}").hasRole("OWNER")
                                .requestMatchers(HttpMethod.GET,"/api/v1/court/{id}/blackouts").hasRole("OWNER")
                                .requestMatchers(HttpMethod.DELETE,"/api/v1/court/{id}/blackouts/{blackoutId}").hasRole("OWNER")
                                .requestMatchers(HttpMethod.POST,"/api/v1/court/{id}/blackouts").hasRole("OWNER")
                                .requestMatchers(HttpMethod.PUT,"/api/v1/court/{id}").hasRole("OWNER")
                                .requestMatchers(HttpMethod.PATCH,"/api/v1/court/{id}/status").hasRole("OWNER")
                                .requestMatchers("/api/v1/court/owner/**").hasRole("OWNER")
                                .requestMatchers("/api/v1/court/**").authenticated()
                                .requestMatchers(HttpMethod.GET,"/api/v1/facility/{id}").permitAll()
                                .requestMatchers(HttpMethod.GET,"/api/v1/facility/{id}/hours").permitAll()
                                .requestMatchers(HttpMethod.PUT,"/api/v1/facility/{id}/hours").hasRole("OWNER")
                                .requestMatchers(HttpMethod.GET,"/api/v1/facility").permitAll()
                                .requestMatchers("/api/v1/facility/**").authenticated()
                        .anyRequest().permitAll())
                .oauth2Login(Customizer.withDefaults())
              .oauth2ResourceServer(resource -> resource.jwt(
                      jwtConfigurer -> jwtConfigurer.jwtAuthenticationConverter(jwtAuthenticationConverter)
              ));

      return http.build();


    }

    @Bean
    PasswordEncoder passwordEncoder(){
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService){
        DaoAuthenticationProvider daoAuthenticationProvider =  new DaoAuthenticationProvider(userDetailsService);
        daoAuthenticationProvider.setPasswordEncoder(passwordEncoder());
        return new ProviderManager(daoAuthenticationProvider);
    }




}
