// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input.office;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

/**
 * What the converters of this package need from the app around them, in 白い熊 製本: an XML pull
 * parser — Android's own on the phone, kXML in the tests on the PC —, a way to be stopped, and
 * a place for what went wrong, which the caller reads after a conversion that failed.
 */
public final class Office {
    private static final ThreadLocal<String> LAST = new ThreadLocal<String>();

    private Office() {}

    static XmlPullParser parser() throws XmlPullParserException {
        final XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setValidating(false);
        // android.util.Xml.FEATURE_RELAXED, by its name: the parser forgives what is not quite XML.
        try {
            factory.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true);
        } catch (XmlPullParserException e) {
            // A parser without the feature reads what is XML.
        }
        return factory.newPullParser();
    }

    static boolean cancelled() {
        return Thread.currentThread().isInterrupted();
    }

    static void failed(Throwable e, Object... about) {
        LAST.set(e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()));
    }

    static void said(Object... what) {
        final StringBuilder all = new StringBuilder();
        for (Object o : what) {
            all.append(all.length() == 0 ? "" : " ").append(o);
        }
        LAST.set(all.toString());
    }

    /**
     * Whether the file at [path] is a document of Word locked with a password: a ".doc" whose
     * header says so, or a ".docx" wrapped into a compound file as its "EncryptedPackage".
     */
    public static boolean locked(String path) {
        try {
            final CompoundFile file = CompoundFile.open(path);
            if (file == null) {
                return false;
            }
            if (file.stream("EncryptedPackage") != null) {
                return true;
            }
            final byte[] word = file.stream("WordDocument");
            return word != null && word.length >= 0x0C && (CompoundFile.readShort(word, 0x0A) & 0x0100) != 0;
        } catch (Throwable e) {
            return false;
        }
    }

    /** What the last conversion on this thread said when it failed; null where it said nothing. Asking clears it. */
    public static String last() {
        final String said = LAST.get();
        LAST.remove();
        return said;
    }
}
