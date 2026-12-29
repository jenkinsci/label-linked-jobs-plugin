/*
 * The MIT License
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is furnished
 * to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package jenkins.plugins.linkedjobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Every key in {@code Messages.properties} resolves to English text. */
public class MessagesTest {

    private Locale defaultLocale;

    @BeforeEach
    void english() {
        defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(defaultLocale);
    }

    @Test
    void everyMessageResolvesToText() throws Exception {
        List<String> checked = new ArrayList<>();
        for (Method m : Messages.class.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers())
                    || !Modifier.isPublic(m.getModifiers())
                    || m.getReturnType() != String.class) {
                continue;
            }
            Object[] args = new Object[m.getParameterCount()];
            Arrays.fill(args, "ARG");
            String text = (String) m.invoke(null, args);
            String key = m.getName().replace('_', '.');
            assertFalse(text == null || text.isBlank(), m.getName() + " is empty");
            assertFalse(text.equals(key), m.getName() + " renders as its key");
            assertFalse(text.contains("{") || text.contains("}"), m.getName() + " has an unfilled argument: " + text);
            checked.add(m.getName());
        }
        assertEquals(9, checked.size(), "messages checked: " + checked);
    }

    @Test
    void englishTextIsUnchanged() {
        assertEquals("Linked Jobs", Messages.AbstractLinkedJobsAction_DisplayName());
        assertEquals("Labels Dashboard", Messages.LabelDashboardAction_DisplayName());
        assertEquals("agent Linked Jobs", Messages.ComputerLinkedJobsAction_Title("agent"));
        assertEquals("linux Linked Jobs", Messages.LabelLinkedJobsAction_Title("linux"));
        assertEquals("linux Linked Jobs", Messages.ComputerLinkedJobsAction_Title("linux"));
        assertEquals("Activate plugin to list projects linked to this label", Messages.LabelExtension_DisplayName());
        assertEquals("Label Linked Jobs", Messages.LabelLinkedJobsCategory_DisplayName());
        assertEquals(
                "Settings of the Linked Jobs pages and the Labels Dashboard",
                Messages.LabelLinkedJobsCategory_Description());
        assertEquals("Label Linked Jobs", Messages.LabelLinkedJobsManagement_DisplayName());
        assertEquals(
                "Choose how the Linked Jobs pages and the Labels Dashboard list jobs.",
                Messages.LabelLinkedJobsManagement_Description());
    }
}
