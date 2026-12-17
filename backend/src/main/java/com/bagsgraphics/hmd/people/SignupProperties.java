package com.bagsgraphics.hmd.people;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** D1: email domains allowed to self-register as students. */
@ConfigurationProperties(prefix = "app.signup")
public record SignupProperties(@DefaultValue("st.knust.edu.gh") List<String> allowedDomains) {}
