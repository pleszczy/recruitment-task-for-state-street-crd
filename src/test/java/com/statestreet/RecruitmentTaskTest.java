package com.statestreet;


import io.micronaut.runtime.EmbeddedApplication;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assertions;

import jakarta.inject.Inject;

@MicronautTest
class RecruitmentTaskTest {

    @Inject
    EmbeddedApplication<?> application;

    @Test
    void should_start_application() {
        Assertions.assertTrue(application.isRunning());
    }

}
