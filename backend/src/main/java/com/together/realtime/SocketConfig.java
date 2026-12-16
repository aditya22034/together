package com.together.realtime;

import com.together.config.AppSettings;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.server.HandshakeInterceptor;
import java.util.Map;

@Configuration
@EnableWebSocket
class SocketConfig implements WebSocketConfigurer {
    private final RoomSocket socket;
    private final AppSettings settings;

    SocketConfig(RoomSocket socket, AppSettings settings) {
        this.socket = socket;
        this.settings = settings;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(socket, "/ws/rooms/*").setAllowedOrigins(settings.origin())
                .addInterceptors(new HandshakeInterceptor() {
                    @Override
                    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                            WebSocketHandler handler, Map<String, Object> attributes) {
                        if (!settings.origin().equals(request.getHeaders().getFirst(HttpHeaders.ORIGIN))) {
                            response.setStatusCode(HttpStatus.FORBIDDEN);
                            return false;
                        }
                        return true;
                    }

                    @Override
                    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                            WebSocketHandler handler, Exception exception) {}
                });
    }
}
