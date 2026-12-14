
package com.foodwaste.foodwaste.repository;

import com.foodwaste.foodwaste.model.NgoFcmToken;
import com.foodwaste.foodwaste.model.NGO;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NgoFcmTokenRepository
        extends JpaRepository<NgoFcmToken, Long> {

    Optional<NgoFcmToken> findByToken(String token);

    List<NgoFcmToken> findByNgo(NGO ngo);
}
