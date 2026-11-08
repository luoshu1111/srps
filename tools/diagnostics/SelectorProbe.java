import java.nio.channels.Selector;
public class SelectorProbe {
    public static void main(String[] args) throws Exception {
        try (var selector = Selector.open()) {
            System.out.println("Selector OK: " + selector.getClass().getName());
        }
    }
}
