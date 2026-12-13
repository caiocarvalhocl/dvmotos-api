package com.dvmotos.service;

import com.dvmotos.dto.request.UserRequest;
import com.dvmotos.dto.request.UserUpdateRequest;
import com.dvmotos.dto.response.UserResponse;
import com.dvmotos.entity.Role;
import com.dvmotos.entity.User;
import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.ResourceNotFoundException;
import com.dvmotos.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // ============ MY PROFILE METHODS ============

    @Transactional
    public UserResponse updateMyProfile(Long id, UserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));

        if (!user.getEmail().equalsIgnoreCase(request.email()) &&
                userRepository.existsByEmail(request.email())) {
            throw new BusinessException("E-mail já cadastrado para outro usuário");
        }

        if (request.role() != null && user.getRole() == Role.ADMIN && user.getRole() != request.role()) {
            throw new BusinessException("Não é possível alterar seu próprio nível de acesso");
        }

        user.setName(request.name());
        user.setEmail(request.email());

        return UserResponse.fromEntity(userRepository.save(user));
    }

    @Transactional
    public void changeMyPassword(Long id, String currentPassword, String newPassword) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BusinessException("Senha atual incorreta");
        }

        if (newPassword == null || newPassword.length() < 6) {
            throw new BusinessException("A nova senha deve ter no mínimo 6 caracteres");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    // ============ ADMIN METHODS ============

    public Page<UserResponse> findAll(Pageable pageable, String search, Boolean active) {
        Page<User> users;

        boolean hasSearch = search != null && !search.isBlank();

        if (hasSearch && active != null) {
            users = userRepository.searchWithStatus(search, active, pageable);
        } else if (hasSearch) {
            users = userRepository.search(search, pageable);
        } else if (active != null) {
            users = userRepository.findByActive(active, pageable);
        } else {
            users = userRepository.findAll(pageable);
        }

        return users.map(UserResponse::fromEntity);
    }

    @Transactional
    public UserResponse findById(Long id) {
        return UserResponse.fromEntity(userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado")));
    }

    @Transactional
    public UserResponse create(UserRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException("E-mail já cadastrado");
        }
        if (request.password() == null || request.password().isBlank()) {
            throw new BusinessException("A senha é obrigatória");
        }
        User user = User.builder()
                .name(request.name())
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(request.role() != null ? request.role() : Role.OPERADOR)
                .active(true).build();
        return UserResponse.fromEntity(userRepository.save(user));
    }

    @Transactional
    public UserResponse update(Long id, UserUpdateRequest request, Long currentUserId) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        if (!user.getEmail().equalsIgnoreCase(request.email()) && userRepository.existsByEmail(request.email())) {
            throw new BusinessException("E-mail já cadastrado para outro usuário");
        }
        user.setName(request.name());
        user.setEmail(request.email());

        if (request.role() != null && user.getRole() != request.role()) {
            if (!isTheUserLogged(id, currentUserId)) {
                user.setRole(request.role());
            } else {
                throw new BusinessException("Não é possível alterar seu próprio nível de acesso");
            }
        }

        return UserResponse.fromEntity(userRepository.save(user));
    }

    @Transactional
    public void delete(Long id, Long currentUserId) {
        ensureNotSelf(id, currentUserId);
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        user.setActive(false);
        userRepository.save(user);
    }

    @Transactional
    public UserResponse activate(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        user.setActive(true);
        return UserResponse.fromEntity(userRepository.save(user));
    }

    @Transactional
    public UserResponse toggleStatus(Long id, Long currentUserId) {
        ensureNotSelf(id, currentUserId);
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        user.setActive(!user.getActive());
        return UserResponse.fromEntity(userRepository.save(user));
    }

    @Transactional
    public void changePassword(Long id, String newPassword) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        if (newPassword == null || newPassword.length() < 6) {
            throw new BusinessException("A senha deve ter no mínimo 6 caracteres");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    private void ensureNotSelf(Long id, Long currentUserId) {
        if (isTheUserLogged(id, currentUserId)) {
            throw new BusinessException("Você não pode ativar ou desativar a própria conta");
        }
    }

    private boolean isTheUserLogged(Long id, Long currentUserId) {
        return id.equals(currentUserId);
    }
}
