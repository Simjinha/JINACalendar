import java.io.*; import java.util.*; import java.util.zip.*;
import org.objectweb.asm.*; import org.objectweb.asm.commons.*;

/** jar 안의 kotlin 패키지 이름을 바꾼다. Robolectric이 kotlin 클래스만 다른 로더로 읽어 줄인 코드와 어긋나는 것을 피한다(테스트 전용) */
public class Relocate {
    public static void main(String[] a) throws Exception {
        Remapper map = new Remapper() { @Override public String map(String n) { return n.startsWith("kotlin/") ? "smallkt/" + n.substring(7) : n; } };
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(a[0])); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (!e.getName().endsWith(".class")) continue;
                ClassWriter w = new ClassWriter(0); new ClassReader(in.readAllBytes()).accept(new ClassRemapper(w, map), 0);
                out.putNextEntry(new ZipEntry(map.map(e.getName().substring(0, e.getName().length() - 6)) + ".class")); out.write(w.toByteArray());
            }
        }
    }
}
