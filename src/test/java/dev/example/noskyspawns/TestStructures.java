package dev.example.noskyspawns;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import io.papermc.paper.registry.RegistryAccess;
import java.lang.reflect.Proxy;
import org.bukkit.Registry;
import org.bukkit.generator.structure.Structure;
import org.mockito.MockedStatic;

/** Creates Structure mocks without a running server. */
final class TestStructures {

    private TestStructures() {
    }

    static Structure create() {
        RegistryAccess access =
                mock(RegistryAccess.class, call -> emptyRegistry());

        // Loading Structure looks up its constants in the server registry.
        try (MockedStatic<RegistryAccess> holder =
                     mockStatic(RegistryAccess.class)) {
            holder.when(RegistryAccess::registryAccess).thenReturn(access);
            return mock(Structure.class);
        }
    }

    /**
     * Must be created on demand: loading Registry itself asks for registries,
     * which is also why Mockito can't mock it.
     */
    private static Object emptyRegistry() {
        return Proxy.newProxyInstance(
                Registry.class.getClassLoader(),
                new Class<?>[] {Registry.class},
                (proxy, method, args) -> null);
    }
}
