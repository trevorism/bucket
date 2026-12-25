package com.trevorism.controller

import com.trevorism.model.Describe
import com.trevorism.service.InMemoryDescribeService
import org.junit.jupiter.api.Test

class DescribeControllerTest {

    private static final List<String> SUPPORTED_OPERATIONS = ["list", "create", "read", "delete"]

    @Test
    void testDescribeListsEverySupportedOperation() {
        assert SUPPORTED_OPERATIONS == describeController().describe()
    }

    @Test
    void testDescribeByIdListsEverySupportedOperation() {
        assert SUPPORTED_OPERATIONS == describeController().operateById("1234")
    }

    @Test
    void testOperateListsEverySupportedOperation() {
        assert SUPPORTED_OPERATIONS == describeController().operate(new Describe(id: "1234", lookup: "object"))
    }

    private static DescribeController describeController() {
        DescribeController controller = new DescribeController()
        controller.service = new InMemoryDescribeService()
        return controller
    }
}
