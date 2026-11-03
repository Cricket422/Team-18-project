package com.groupproject.hardwareapi.security;

import com.groupproject.hardwareapi.dao.UserDao;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** How Spring Security looks up an account when someone logs in: by email, from {@link UserDao}. */
@Service
public class AccountUserDetailsService implements UserDetailsService {

    private final UserDao users;

    public AccountUserDetailsService(UserDao users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(email.trim())
                .map(AccountPrincipal::new)
                .orElseThrow(() -> new UsernameNotFoundException("No account for that email"));
    }
}
