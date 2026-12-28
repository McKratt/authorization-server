package archfixtures.application.port.in;

/** Violation: with the inherited method, this port offers two use cases. */
public interface ThingRemoval extends ThingCreation {

    void removeThing();
}
