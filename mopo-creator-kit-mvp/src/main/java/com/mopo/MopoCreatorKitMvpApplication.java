package com.mopo;

import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class MopoCreatorKitMvpApplication {

    public static void main(String[] args) {
        SpringApplication.run(MopoCreatorKitMvpApplication.class, args);
    }

    @Bean
    CommandLineRunner init(UserRepository userRepository, PromotionRepository promotionRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            // Create demo B2B user (Studio)
            if (!userRepository.existsByEmail("studio@mopo.com")) {
                userRepository.save(new User(
                    "Demo Studio",
                    "studio@mopo.com",
                    passwordEncoder.encode("studio123"),
                    UserRole.B2B_USER,
                    "Warner Bros Studios"
                ));
            }

            // Create demo B2C user (Fan)
            if (!userRepository.existsByEmail("fan@mopo.com")) {
                userRepository.save(new User(
                    "Demo Fan",
                    "fan@mopo.com",
                    passwordEncoder.encode("fan123"),
                    UserRole.B2C_USER,
                    null
                ));
            }

            // Seed promotions if empty
            if (promotionRepository.count() == 0) {
                promotionRepository.save(new Promotion(
                    "Action Blockbuster",
                    "Exclusive premiere tickets giveaway. Don't miss the action!",
                    "/img/91AruHzwGgL._AC_UF894,1000_QL80_.jpg"
                ));
                promotionRepository.save(new Promotion(
                    "Sci-Fi Adventure",
                    "Join the contest to win merchandise from the movie.",
                    "/img/martian.svg"
                ));
                promotionRepository.save(new Promotion(
                    "Indra",
                    "Get a 2-for-1 ticket offer for the opening weekend.",
                    "/img/indra.jpeg"
                ));
            }
        };
    }
}
