import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

class Good {
    int count(Map<String, Integer> map, String key) {
        return map.getOrDefault(key, 0);
    }

    boolean isSet(AtomicReference<String> reference) {
        return reference.get() != null;
    }
}
