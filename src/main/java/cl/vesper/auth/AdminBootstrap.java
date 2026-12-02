package cl.vesper.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
class AdminBootstrap implements ApplicationRunner {
    private final UserService users;
    private final String email;
    private final String password;

    AdminBootstrap(UserService users, @Value("${app.admin.email:}") String email,
                   @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        users.bootstrap(email, password);
    }
}
