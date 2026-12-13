package com.dvmotos.service;

import com.dvmotos.dto.request.UserRequest;
import com.dvmotos.dto.request.UserUpdateRequest;
import com.dvmotos.dto.response.UserResponse;
import com.dvmotos.entity.Role;
import com.dvmotos.entity.User;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    private User user;
    private UserRequest userRequest;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .name("Admin")
                .email("admin@dvmotos.com.br")
                .passwordHash("hashedPassword")
                .role(Role.ADMIN)
                .active(true)
                .build();
        user.setId(1L);

        userRequest = UserRequest.builder()
                .name("Admin")
                .email("admin@dvmotos.com.br")
                .password("admin123")
                .role(Role.ADMIN)
                .build();
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("deve criar usuário com sucesso")
        void shouldCreateUserSuccessfully() {
            when(userRepository.existsByEmail("admin@dvmotos.com.br")).thenReturn(false);
            when(passwordEncoder.encode("admin123")).thenReturn("hashedPassword");
            when(userRepository.save(any(User.class))).thenReturn(user);

            UserResponse result = userService.create(userRequest);

            assertThat(result.name()).isEqualTo("Admin");
            assertThat(result.email()).isEqualTo("admin@dvmotos.com.br");
            assertThat(result.role()).isEqualTo(Role.ADMIN);
            verify(userRepository).save(any(User.class));
        }

        @Test
        @DisplayName("deve lançar exceção quando email duplicado")
        void shouldThrowExceptionWhenEmailDuplicated() {
            when(userRepository.existsByEmail("admin@dvmotos.com.br")).thenReturn(true);

            assertThatThrownBy(() -> userService.create(userRequest))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("E-mail já cadastrado");

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve lançar exceção quando senha não informada")
        void shouldThrowExceptionWhenPasswordNotProvided() {
            userRequest = userRequest.toBuilder().password(null).build();
            when(userRepository.existsByEmail("admin@dvmotos.com.br")).thenReturn(false);

            assertThatThrownBy(() -> userService.create(userRequest))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("A senha é obrigatória");
        }

        @Test
        @DisplayName("deve usar role OPERADOR como padrão")
        void shouldUseOperadorAsDefaultRole() {
            userRequest = userRequest.toBuilder().role(null).build();
            when(userRepository.existsByEmail("admin@dvmotos.com.br")).thenReturn(false);
            when(passwordEncoder.encode("admin123")).thenReturn("hashedPassword");
            when(userRepository.save(any(User.class))).thenAnswer(i -> {
                User u = i.getArgument(0);
                u.setId(1L);
                return u;
            });

            UserResponse result = userService.create(userRequest);

            assertThat(result.role()).isEqualTo(Role.OPERADOR);
        }
    }

    @Nested
    @DisplayName("changeMyPassword")
    class ChangeMyPassword {

        @Test
        @DisplayName("deve alterar senha com sucesso")
        void shouldChangePasswordSuccessfully() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("senhaAtual", "hashedPassword")).thenReturn(true);
            when(passwordEncoder.encode("novaSenha")).thenReturn("newHashedPassword");

            userService.changeMyPassword(1L, "senhaAtual", "novaSenha");

            verify(userRepository).save(any(User.class));
        }

        @Test
        @DisplayName("deve lançar exceção quando senha atual incorreta")
        void shouldThrowExceptionWhenCurrentPasswordIncorrect() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("senhaErrada", "hashedPassword")).thenReturn(false);

            assertThatThrownBy(() -> userService.changeMyPassword(1L, "senhaErrada", "novaSenha"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Senha atual incorreta");

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve lançar exceção quando nova senha muito curta")
        void shouldThrowExceptionWhenNewPasswordTooShort() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("senhaAtual", "hashedPassword")).thenReturn(true);

            assertThatThrownBy(() -> userService.changeMyPassword(1L, "senhaAtual", "123"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("no mínimo 6 caracteres");
        }
    }

    @Nested
    @DisplayName("toggleStatus")
    class ToggleStatus {

        @Test
        @DisplayName("deve desativar usuário ativo")
        void shouldDeactivateActiveUser() {
            user.setActive(true);
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserResponse result = userService.toggleStatus(1L, 2L);

            assertThat(result.active()).isFalse();
        }

        @Test
        @DisplayName("deve ativar usuário inativo")
        void shouldActivateInactiveUser() {
            user.setActive(false);
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserResponse result = userService.toggleStatus(1L, 2L);

            assertThat(result.active()).isTrue();
        }

        @Test
        @DisplayName("deve impedir que o usuário altere o próprio status")
        void shouldNotToggleOwnStatus() {
            assertThatThrownBy(() -> userService.toggleStatus(1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("própria conta");

            verify(userRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("updateMyProfile")
    class UpdateMyProfile {

        @Test
        @DisplayName("deve bloquear um admin trocar seu próprio nível de acesso (updateMyProfile)")
        void shouldBlockChangeOwnRole() {
            UserRequest request = UserRequest
                    .builder()
                    .name(user.getName())
                    .email(user.getEmail())
                    .role(Role.OPERADOR)
                    .build();

            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.updateMyProfile(user.getId(), request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Não é possível alterar seu próprio nível de acesso");
            assertThat(user.getRole()).isEqualTo(Role.ADMIN);
            verify(userRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("deve permitir que um admin promova um operador")
        void shouldPromoteOperatorToAdmin() {
            user.setId(2L);
            user.setRole(Role.OPERADOR);
            UserUpdateRequest request = UserUpdateRequest
                    .builder()
                    .name(user.getName())
                    .email(user.getEmail())
                    .role(Role.ADMIN)
                    .build();

            when(userRepository.findById(2L)).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserResponse result = userService.update(2L, request, 1L);

            assertThat(result.role()).isEqualTo(Role.ADMIN);
        }

        @Test
        @DisplayName("deve permitir que um admin altere o próprio nome mantendo o nível de acesso")
        void shouldUpdateOwnNameKeepingRole() {
            UserUpdateRequest request = UserUpdateRequest
                    .builder()
                    .name("Novo Nome")
                    .email(user.getEmail())
                    .role(Role.ADMIN)
                    .build();

            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserResponse result = userService.update(1L, request, 1L);

            assertThat(result.name()).isEqualTo("Novo Nome");
            assertThat(result.role()).isEqualTo(Role.ADMIN);
        }

        @Test
        @DisplayName("deve bloquear um admin trocar seu próprio nível de acesso (update)")
        void shouldBlockChangeOwnRoleOnUpdate() {
            UserUpdateRequest request = UserUpdateRequest
                    .builder()
                    .name(user.getName())
                    .email(user.getEmail())
                    .role(Role.OPERADOR)
                    .build();

            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.update(user.getId(), request, user.getId()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Não é possível alterar seu próprio nível de acesso");
            assertThat(user.getRole()).isEqualTo(Role.ADMIN);
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("deve bloquear a troca do próprio nível de acesso com id acima de 127")
        void shouldBlockChangeOwnRoleWithLargeId() {
            user.setId(200L);
            UserUpdateRequest request = UserUpdateRequest
                    .builder()
                    .name(user.getName())
                    .email(user.getEmail())
                    .role(Role.OPERADOR)
                    .build();

            when(userRepository.findById(200L)).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.update(200L, request, 200L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Não é possível alterar seu próprio nível de acesso");
            verify(userRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("deve impedir que o usuário desative a própria conta")
        void shouldNotDeactivateOwnAccount() {
            assertThatThrownBy(() -> userService.delete(1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("própria conta");

            verify(userRepository, never()).save(any());
        }
    }
}
