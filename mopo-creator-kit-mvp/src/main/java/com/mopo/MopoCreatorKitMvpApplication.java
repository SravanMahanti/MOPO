package com.mopo;

import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class MopoCreatorKitMvpApplication {

    public static void main(String[] args) {
        SpringApplication.run(MopoCreatorKitMvpApplication.class, args);
    }

    @Bean
    CommandLineRunner init(UserRepository userRepository, PromotionRepository promotionRepository) {
        return args -> {
            userRepository.save(new User("Sravan"));
            userRepository.save(new User("Copilot"));

            // Clear existing promotions and reseed with user-provided sample posters
            promotionRepository.deleteAll();

            promotionRepository.save(new Promotion("Action Blockbuster", "Exclusive premiere tickets giveaway. Don't miss the action!", "/img/91AruHzwGgL._AC_UF894,1000_QL80_.jpg"));
            promotionRepository.save(new Promotion("Sci-Fi Adventure", "Join the contest to win merchandise from the movie.", "/img/martian.svg"));
            promotionRepository.save(new Promotion("Indra", "Get a 2-for-1 ticket offer for the opening weekend.", "/img/indra.jpeg"));
        };
    }
}
