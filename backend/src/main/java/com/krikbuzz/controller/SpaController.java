package com.krikbuzz.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Lets the bundled React app handle its own routes on refresh. */
@Controller
public class SpaController {
    @GetMapping({"/login", "/signup"})
    String index() { return "forward:/index.html"; }
}
