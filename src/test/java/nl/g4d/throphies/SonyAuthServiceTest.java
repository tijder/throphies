package nl.g4d.throphies;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Hits the live Sony auth endpoint and needs a fresh npsso; run manually only.")
class SonyAuthServiceTest {

    @Autowired
    SonyAuthService subject;

    @Test
    public void test() throws Exception {
        // Put a fresh npsso in the PSN_NPSSO env var when running this manually;
        // never commit a real token here.
        String npsso = System.getenv("PSN_NPSSO");
        String token = subject.getAuthenticationToken(npsso);
        System.out.println("Hello " + token + "!");
    }

}