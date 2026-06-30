package nl.g4d.throphies;

import nl.g4d.throphies.model.Localized;
import nl.g4d.throphies.model.MergedExport;
import nl.g4d.throphies.model.TrophyExport;
import nl.g4d.throphies.psn.SonyTrophyClient;
import nl.g4d.throphies.steam.SteamCommunityClient;
import nl.g4d.throphies.steam.SteamWebApiClient;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;

import java.util.List;

/**
 * GraalVM reachability metadata. Feign builds each client as a JDK dynamic proxy
 * and reads the {@code @RequestLine}/{@code @Param} annotations reflectively, so
 * the proxies and interface methods must be registered. Jackson serialises the
 * export records reflectively, so their full type graph is registered too.
 */
public class NativeHints implements RuntimeHintsRegistrar {

    @Override
    public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
        List<Class<?>> feignClients = List.of(
                SonyAuthClient.class,
                SonyTrophyClient.class,
                SteamWebApiClient.class,
                SteamCommunityClient.class
        );
        for (Class<?> client : feignClients) {
            hints.proxies().registerJdkProxy(client);
            hints.reflection().registerType(client,
                    MemberCategory.INVOKE_DECLARED_METHODS,
                    MemberCategory.INVOKE_PUBLIC_METHODS);
        }

        // Register the export model graphs for Jackson serialisation in the
        // native image, records included.
        BindingReflectionHintsRegistrar binding = new BindingReflectionHintsRegistrar();
        binding.registerReflectionHints(hints.reflection(), TrophyExport.class);
        binding.registerReflectionHints(hints.reflection(), MergedExport.class);
        // Localized serialises via @JsonValue / @JsonCreator, so register it explicitly.
        binding.registerReflectionHints(hints.reflection(), Localized.class);
    }
}
