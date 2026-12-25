package com.trevorism.controller

import com.trevorism.secure.Secure
import com.trevorism.service.DataRepository
import io.micronaut.core.io.buffer.ReadBufferFactory
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.Status
import io.micronaut.http.exceptions.HttpStatusException
import io.micronaut.http.multipart.CompletedFileUpload
import io.micronaut.http.multipart.FormFieldMetadata
import org.junit.jupiter.api.Test

import java.lang.annotation.Annotation
import java.lang.reflect.Method

import static org.junit.jupiter.api.Assertions.assertThrows

class ObjectControllerTest {

    @Test
    void testListReturnsEveryFileFromTheRepository() {
        ObjectController controller = controllerBackedBy([listAllFiles: { -> ["a.txt", "docs/b.txt"] }])

        assert ["a.txt", "docs/b.txt"] == controller.listTables()
    }

    @Test
    void testListReturnsAnEmptyListForAnEmptyBucket() {
        assert [] == controllerBackedBy([listAllFiles: { -> [] }]).listTables()
    }

    @Test
    void testReadReturnsTheStoredContent() {
        List<String> requested = []
        ObjectController controller = controllerBackedBy([read: { String path ->
            requested << path
            "payload".getBytes("UTF-8")
        }])

        assert "payload" == new String(controller.read("docs/b.txt"), "UTF-8")
        assert ["docs/b.txt"] == requested
    }

    @Test
    void testReadOfAMissingObjectIsNotFound() {
        ObjectController controller = controllerBackedBy([read: { String path -> null }])

        HttpStatusException rejected = assertThrows(HttpStatusException) { controller.read("absent.txt") }

        assert HttpStatus.NOT_FOUND == rejected.status
        assert rejected.message.contains("absent.txt")
    }

    @Test
    void testDeleteReturnsTheDeletedPath() {
        List<String> requested = []
        ObjectController controller = controllerBackedBy([delete: { String path ->
            requested << path
            path
        }])

        assert "doomed.txt" == controller.delete("doomed.txt")
        assert ["doomed.txt"] == requested
    }

    @Test
    void testDeleteOfAMissingObjectIsNotFound() {
        ObjectController controller = controllerBackedBy([delete: { String path -> null }])

        HttpStatusException rejected = assertThrows(HttpStatusException) { controller.delete("absent.txt") }

        assert HttpStatus.NOT_FOUND == rejected.status
        assert rejected.message.contains("absent.txt")
    }

    @Test
    void testUploadReturnsThePathItStoredUnder() {
        List<String> requested = []
        CompletedFileUpload file = upload("payload")
        ObjectController controller = controllerBackedBy([create: { String path, CompletedFileUpload uploaded ->
            requested << path
            assert uploaded.is(file)
            path
        }])

        assert "docs/new.txt" == controller.upload("docs/new.txt", file)
        assert ["docs/new.txt"] == requested
    }

    @Test
    void testUploadRejectedByStorageIsBadRequestRatherThanServerError() {
        ObjectController controller = controllerBackedBy([create: { String path, CompletedFileUpload uploaded ->
            throw new IllegalStateException("precondition failed")
        }])

        HttpStatusException rejected = assertThrows(HttpStatusException) {
            controller.upload("contended.txt", upload("payload"))
        }

        assert HttpStatus.BAD_REQUEST == rejected.status
        assert rejected.message.contains("contended.txt")
    }

    @Test
    void testUploadRespondsWithCreated() {
        Method upload = ObjectController.getMethod("upload", String, CompletedFileUpload)

        assert HttpStatus.CREATED == upload.getAnnotation(Status).value()
    }

    @Test
    void testEveryRouteIsSecured() {
        List<Method> routes = routeMethods()

        assert !routes.isEmpty()
        assert [] == routes.findAll { !it.isAnnotationPresent(Secure) }*.name
    }

    private static List<Method> routeMethods() {
        List<Class<? extends Annotation>> httpMethods = [Get, Post, Put, Delete]
        return ObjectController.declaredMethods.findAll { Method method ->
            httpMethods.any { method.isAnnotationPresent(it) }
        }
    }

    @Test
    void testReadOfAZeroByteObjectReturnsItRatherThanNotFound() {
        ObjectController controller = controllerBackedBy([read: { String path -> new byte[0] }])

        assert 0 == controller.read("empty.txt").length
    }

    private static ObjectController controllerBackedBy(Map<String, Closure> repository) {
        ObjectController controller = new ObjectController()
        controller.repository = repository as DataRepository
        return controller
    }

    private static CompletedFileUpload upload(String content) {
        FormFieldMetadata metadata = new FormFieldMetadata("file", "upload.txt", MediaType.TEXT_PLAIN_TYPE)
        return CompletedFileUpload.ofMemory(metadata, ReadBufferFactory.getJdkFactory().adapt(content.getBytes("UTF-8")))
    }
}
