package com.wrinklewars.repositories;
import com.wrinklewars.entities.CookiePreference;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface CookiePreferenceRepository extends JpaRepository<CookiePreference,Long>{
    Optional<CookiePreference> findByUserId(Integer userId);
}
