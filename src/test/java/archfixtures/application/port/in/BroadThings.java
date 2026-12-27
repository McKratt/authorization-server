package archfixtures.application.port.in;

/** Violation: an incoming port offering two use cases. */
public interface BroadThings {

    void createThing();

    void deleteThing();
}
