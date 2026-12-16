package com.together.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class SpaController {
    @GetMapping({"/login", "/register", "/profile", "/discover", "/moderation", "/community", "/forgot-password", "/reset-password", "/verify-email", "/rooms", "/rooms/{id}", "/join/{code}"})
    String browserRoute() {
        return "forward:/index.html";
    }
}
