package com.jessy.booking_project.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.jessy.booking_project.security.JwtTokenProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceEnsureUserWithPasswordTest {

    @Mock UserRepository userRepository;
    @Mock UserMapper userMapper;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtTokenProvider jwtTokenProvider;
    @InjectMocks AuthService authService;

    @Test
    @DisplayName("帳號不存在 → 用這組密碼建立")
    void missing_createsUser() {
        when(userRepository.findByAccount("admin")).thenReturn(Optional.empty());
        when(userRepository.existsByAccount("admin")).thenReturn(false);
        when(passwordEncoder.encode("new-secret")).thenReturn("hashed-new");

        authService.ensureUserWithPassword("admin", "new-secret", User.ROLE_ADMIN);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("hashed-new");
        assertThat(saved.getValue().getRole()).isEqualTo(User.ROLE_ADMIN);
    }

    @Test
    @DisplayName("帳號存在但密碼不同 → 改成這組密碼")
    void existingWithOtherPassword_updatesPassword() {
        User admin = User.builder().account("admin").password("hashed-old").role(User.ROLE_ADMIN).build();
        when(userRepository.findByAccount("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("new-secret", "hashed-old")).thenReturn(false);
        when(passwordEncoder.encode("new-secret")).thenReturn("hashed-new");

        authService.ensureUserWithPassword("admin", "new-secret", User.ROLE_ADMIN);

        assertThat(admin.getPassword()).isEqualTo("hashed-new");
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("密碼已經相同 → 不重新雜湊")
    void existingWithSamePassword_doesNothing() {
        User admin = User.builder().account("admin").password("hashed-same").role(User.ROLE_ADMIN).build();
        when(userRepository.findByAccount("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("same", "hashed-same")).thenReturn(true);

        authService.ensureUserWithPassword("admin", "same", User.ROLE_ADMIN);

        assertThat(admin.getPassword()).isEqualTo("hashed-same");
        verify(passwordEncoder, never()).encode(any());
    }
}
