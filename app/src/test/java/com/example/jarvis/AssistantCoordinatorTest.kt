package com.example.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantCoordinatorTest {
    @Test
    fun securityAndIpcSelectOnlyUltron() {
        assertEquals(listOf("ULTRON"), AssistantCoordinator.selectParticipants("Review IPC authentication and security"))
    }

    @Test
    fun designAndExecutionSelectMayaAndBijli() {
        assertEquals(listOf("MAYA", "BIJLI"), AssistantCoordinator.selectParticipants("Design a project plan and build the workflow"))
    }

    @Test
    fun unrelatedSmallTalkDoesNotWakeSpecialists() {
        assertEquals(emptyList<String>(), AssistantCoordinator.selectParticipants("What time is it?"))
    }

    @Test
    fun marathiSecurityRequestSelectsUltron() {
        assertEquals(listOf("ULTRON"), AssistantCoordinator.selectParticipants("मोबाईल ॲपची सुरक्षा तपासा"))
    }
}
