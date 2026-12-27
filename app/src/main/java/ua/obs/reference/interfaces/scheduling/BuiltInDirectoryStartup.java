package ua.obs.reference.interfaces.scheduling;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import ua.obs.reference.application.BuiltInDirectories;
import ua.obs.reference.application.DirectoryLoader;

@Component
class BuiltInDirectoryStartup implements ApplicationRunner {
    private final BuiltInDirectories builtIn;
    private final DirectoryLoader loader;
    BuiltInDirectoryStartup(BuiltInDirectories builtIn, DirectoryLoader loader) { this.builtIn = builtIn; this.loader = loader; }
    @Override public void run(ApplicationArguments arguments) { builtIn.all().forEach(loader::load); }
}
