package archfixtures.application.port.in;

/** Violation: an incoming port named after a use case (ThingCreation), not after its business object (ThingManagement). */
public interface ThingCreation {

    void createThing();
}
