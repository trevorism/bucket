package com.trevorism

import com.trevorism.controller.ObjectController
import com.trevorism.service.CloudStorageRepository
import io.micronaut.runtime.EmbeddedApplication
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Test

@MicronautTest
class ApplicationTest {

    @Inject
    EmbeddedApplication<?> application

    @Inject
    ObjectController objectController

    @Test
    void testApplicationContextStarts() {
        assert application.running
    }

    @Test
    void testObjectRoutesAreWiredToCloudStorage() {
        assert objectController.repository instanceof CloudStorageRepository
    }

}
