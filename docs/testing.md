# Test conventions

## Kinds of test

| Kind        | Class name          | Setup                                        |
| ----------- | ------------------- | -------------------------------------------- |
| Service     | `XServiceTest`      | `@ExtendWith(MockitoExtension.class)`        |
| Request DTO | `XRequestTest`      | no Spring; a `Validator` or the builder      |
| Integration | `XIntegrationTest`  | extends `com.dvmotos.IntegrationTest`        |

`IntegrationTest` starts the application with the `test` profile and provides `mockMvc`, the repositories and an `admin` user. It empties the database before and after each test, so tests do not clean up or depend on order. Use `authorized(request)` to send a request as the admin, and `createUser` and `bearer` for another user.

Do not repeat `@SpringBootTest`, `@AutoConfigureMockMvc` or `@ActiveProfiles` in a subclass. Declare `@SpringBootTest` again only to override a property.

## Structure

A class that covers more than one method or endpoint groups its tests in `@Nested` classes, one for each. The `@DisplayName` of the group is the method (`create`) or the endpoint (`POST /vehicles`). A class with a single subject stays flat.

Order inside a class:

1. constants
2. injected dependencies and mocks
3. test data fields
4. `@BeforeEach` and `@AfterEach`
5. tests or `@Nested` groups
6. private helpers

## Naming and assertions

- Methods are in English and start with `should`.
- Every test has a `@DisplayName` in Portuguese that states the expected behavior with `deve` or `não deve`.
- Assertions use AssertJ (`assertThat`), except HTTP responses, which use MockMvc's `andExpect`.
