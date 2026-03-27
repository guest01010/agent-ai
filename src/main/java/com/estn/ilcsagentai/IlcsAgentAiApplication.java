package com.estn.ilcsagentai;

import com.estn.ilcsagentai.entities.Etudiant;
import com.estn.ilcsagentai.repositories.EudiantRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class IlcsAgentAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(IlcsAgentAiApplication.class, args);
    }

    @Bean
    CommandLineRunner init(EudiantRepository repo) {
        return args -> {
            repo.save(
                    new Etudiant().builder()
                            .apogee("123456")
                            .nom("ouazzou")
                            .prenom("mohamed amine")
                            .filiere("ILCS")
                            .niveau("1A")
                            .note(16.5)
                            .build()
            );
            repo.save(
                    new Etudiant().builder()
                            .apogee("123457")
                            .nom("reda")
                            .prenom("el bikri")
                            .filiere("ILCS")
                            .niveau("2A")
                            .note(16.5)
                            .build()
            );

        };
    }
}
