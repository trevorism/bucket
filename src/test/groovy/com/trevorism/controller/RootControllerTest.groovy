package com.trevorism.controller

import com.trevorism.AppVersion
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.junit.jupiter.api.Test

/**
 * @author tbrooks
 */
class RootControllerTest {

    @Test
    void testRootControllerEndpoints(){
        RootController rootController = new RootController()
        assert rootController.index().getBody().get().contains("/help")
    }

    @Test
    void testRootControllerPing(){
        RootController rootController = new RootController()
        assert rootController.ping() == "pong"
    }

    @Test
    void testRootControllerHelpRedirectsToSwagger(){
        HttpResponse<String> help = new RootController().help()

        assert HttpStatus.MOVED_PERMANENTLY == help.status()
        assert "swagger-ui/index.html" == help.header(HttpHeaders.LOCATION)
    }

    @Test
    void testRootControllerVersionMatchesTheBuiltVersion(){
        assert AppVersion.SEMVER == new RootController().version()
    }

    @Test
    void testPublishedHelpResponseCodeMatchesWhatHelpActuallyReturns(){
        ApiResponse documented = RootController.getDeclaredMethod("help").getAnnotation(ApiResponse)

        assert documented.responseCode() == String.valueOf(new RootController().help().status().code)
    }
}
