package com.courtslot.courtslot_backend.security;


import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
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
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {



    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter jwtAuthenticationConverter,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) throws Exception {
      var paths = PathPatternRequestMatcher.withDefaults();
      var booking = new OrRequestMatcher(
              paths.matcher(HttpMethod.GET, "/api/v1/booking/{id}"),
              paths.matcher(HttpMethod.POST, "/api/v1/booking"),
              paths.matcher(HttpMethod.PATCH, "/api/v1/booking/{id}/cancel"));
      var bearer = new BearerTokenAuthenticationEntryPoint();
      // Authentication errors occur before MVC. Preserve the bearer challenge and let advice render the body.
      AuthenticationEntryPoint entryPoint = (request, response, failure) -> {
          bearer.commence(request, response, failure);
          if (booking.matches(request)) {
              resolver.resolveException(request, response, null, new BadCredentialsException("Customer authentication required"));
          }
      };
      http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
              .csrf(AbstractHttpConfigurer::disable)
              .exceptionHandling(exceptions -> exceptions
                      .defaultAuthenticationEntryPointFor(entryPoint, PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                      .defaultAccessDeniedHandlerFor((request, response, failure) ->
                              resolver.resolveException(request, response, null,
                                      new AccessDeniedException("Customer account required")), booking))
                .authorizeHttpRequests(auth ->
                        auth.requestMatchers("/api/v1/auth/me").authenticated()
                            .requestMatchers("/api/v1/auth/**").permitAll()
                                .requestMatchers(booking).hasRole("CUSTOMER")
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
              .oauth2ResourceServer(resource -> resource.authenticationEntryPoint(entryPoint).jwt(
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
