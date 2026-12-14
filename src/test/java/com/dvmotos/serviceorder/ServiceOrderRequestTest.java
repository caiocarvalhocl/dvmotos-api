package com.dvmotos.serviceorder;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceOrderRequestTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0, 15000 })
    @DisplayName("deve aceitar quilometragem de entrada vazia, zero ou positiva")
    void shouldAcceptValidMileage(Integer mileage) {
        Set<ConstraintViolation<ServiceOrderRequest>> violations = validator.validate(requestWithMileage(mileage));

        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("deve recusar quilometragem de entrada negativa")
    void shouldRejectNegativeMileage() {
        Set<ConstraintViolation<ServiceOrderRequest>> violations = validator.validate(requestWithMileage(-1));

        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("entryMileage"));
    }

    private ServiceOrderRequest requestWithMileage(Integer entryMileage) {
        return ServiceOrderRequest.builder()
                .clientId(1L)
                .vehicleId(1L)
                .entryMileage(entryMileage)
                .build();
    }
}
