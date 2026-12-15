package io.github.fedetammaro.fyf.repository;

import io.github.fedetammaro.fyf.model.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUsernameIgnoreCase(String username);

    Optional<Account> findByAuthToken(String authToken);
}
