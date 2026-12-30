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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.Computer;
import hudson.model.Descriptor;
import hudson.model.FreeStyleProject;
import hudson.model.Item;
import hudson.model.Label;
import hudson.model.Node;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.labels.LabelAtom;
import hudson.plugins.parameterizedtrigger.BlockableBuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import hudson.slaves.Cloud;
import hudson.slaves.NodeProvisioner;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import jenkins.model.Jenkins;
import jenkins.plugins.linkedjobs.extensions.LabelExtension;
import jenkins.plugins.linkedjobs.settings.GlobalSettings;
import net.sf.json.JSONObject;
import org.htmlunit.html.DomElement;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockAuthorizationStrategy;
import org.jvnet.hudson.test.TestExtension;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.LabelParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;

/**
 * Loads every page the plugin contributes and checks that the English text, read from the
 * {@code .properties} files, is rendered and that no message key shows up instead.
 */
@WithJenkins
public class LocalizedPagesTest {

    /** A message key that failed to resolve is rendered as the key itself, e.g. {@code NoOrphanedJobs}. */
    private static final Pattern RAW_KEY = Pattern.compile("\\b[A-Z][a-z]+(?:[A-Z][a-z]+){2,}\\b|\\?\\?\\?");

    @Test
    void labelsDashboard(JenkinsRule j) throws Exception {
        populate(j);
        var clouds = j.jenkins.clouds.stream().map(TestCloud.class::cast).toList();
        clouds.forEach(cloud -> cloud.checks.clear());
        String text = pageText(j, "labelsdashboard/");
        // On a cold cache Jenkins.getLabels() also checks clouds during template discovery.
        clouds.forEach(cloud -> assertTrue(cloud.checks.containsKey("cloudy")));
        clouds.forEach(cloud -> cloud.checks.forEach((label, count) -> assertTrue(count <= 2, label)));
        String orphaned = text.substring(text.indexOf("Orphaned Jobs"), text.indexOf("Single-agent Jobs"));
        String single = text.substring(text.indexOf("Single-agent Jobs"), text.indexOf("Label-less jobs"));
        assertContainsAll(
                orphaned, "build-nowhere", "build-cloudy-jdk", "target-nowhere (trigger-nowhere)", "param-nowhere");
        assertContainsAll(single, "build-linux", "build-linux-jdk", "target-linux (trigger-linux)", "param-linux");
        assertFalse(orphaned.contains("build-linux"));
        assertFalse(single.contains("build-nowhere"));
        assertFalse(text.contains("build-cloudy\t"));
        assertFalse(text.contains("build-cloudy-2"));
        try (var wc = j.createWebClient()) {
            clouds.get(0).labelString = "solo";
            clouds.forEach(cloud -> cloud.checks.clear());
            String api = wc.goTo("labelsdashboard/api/json", "application/json")
                    .getWebResponse()
                    .getContentAsString();
            clouds.forEach(TestCloud::assertNoDuplicateChecks);
            var labels = JSONObject.fromObject(api).getJSONArray("labels");
            var cloudy = labels.getJSONObject(0);
            assertEquals("cloudy", cloudy.getString("label"));
            assertEquals(3, cloudy.getInt("jobsCount"));
            assertEquals(0, cloudy.getInt("nodesCount"));
            assertEquals(1, cloudy.getInt("cloudsCount"));
            clouds.forEach(cloud -> assertEquals(1, cloud.checks.get("cloudy")));
            var linux = labels.getJSONObject(2);
            assertEquals("linux", linux.getString("label"));
            assertEquals(2, linux.getInt("jobsCount"));
            assertEquals(1, linux.getInt("nodesCount"));
            assertEquals(1, linux.getInt("triggeredJobsCount"));
            assertEquals(1, linux.getInt("jobsWithLabelDefaultValueCount"));
        }
        clouds.get(1).labelString = "solo";
        clouds.forEach(cloud -> cloud.checks.clear());
        String changedPage = pageText(j, "labelsdashboard/");
        String changedOrphans =
                changedPage.substring(changedPage.indexOf("Orphaned Jobs"), changedPage.indexOf("Single-agent Jobs"));
        assertContainsAll(changedOrphans, "build-cloudy\t", "build-cloudy-2");
        clouds.forEach(cloud -> assertEquals(1, cloud.checks.get("cloudy")));
        clouds.forEach(TestCloud::assertNoDuplicateChecks);
        assertContainsAll(
                text,
                "Labels Dashboard",
                "Labels",
                "Label",
                "# of Jobs",
                "# of Triggered Job Configurations",
                "# of Default Label Job Configurations",
                "# of Agents",
                "# of Clouds",
                "Agents",
                "Name",
                "Orphaned Jobs",
                "The following job(s) cannot run on any agent because of label (mis-)configuration. Get to it!",
                "Orphaned triggered jobs (triggering job(s)):",
                "Orphaned jobs, considering their default Label parameter value:",
                "Single-agent Jobs",
                "The following job(s) can run on only one agent because of label (mis-)configuration,"
                        + " so you may have trouble if their dedicated agent goes down.",
                "Triggered jobs (triggering job(s)):",
                "By default value:",
                "Label-less jobs",
                "The following job(s) have no assigned labels.",
                "tooltip: The number of jobs that are triggered by other jobs using the Label with a Node/Label Parameter",
                "tooltip: The number of jobs that have the label as default value for their Node/Label Parameter",
                "tooltip: The number of agents with the label",
                "tooltip: The number of clouds that can provision agents for the label",
                "tooltip: The number of jobs that are triggered by other jobs using the agent name"
                        + " with a Node/Label Parameter",
                "tooltip: The number of jobs that have the agent name as default value for their Node/Label Parameter",
                "tooltip: Label is not used anywhere. You should verify your configuration.",
                "tooltip: Label not served by any agent or cloud. You should verify your configuration.",
                "tooltip: Activate Linked Jobs page to know more");
        assertNoRawKey(text);
    }

    @Test
    void dashboardCanFilterDisabledJobsWithoutChangingTheDefault(JenkinsRule j) throws Exception {
        job(j, "enabled", "linux");
        job(j, "disabled", "linux").disable();

        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setJavaScriptEnabled(false);
        HtmlPage all = wc.goTo("labelsdashboard/");
        HtmlPage enabled = wc.goTo("labelsdashboard/?enabledOnly=true");
        String row = "//tr[td[@class='label']/a='linux']";
        DomElement allCount = all.getFirstByXPath(row + "/td[2]");
        DomElement enabledCount = enabled.getFirstByXPath(row + "/td[2]");
        assertNotNull(allCount);
        assertNotNull(enabledCount);
        assertEquals("2", allCount.asNormalizedText());
        assertEquals("1", enabledCount.asNormalizedText());
        assertNotNull(enabled.getFirstByXPath("//a[@href='?enabledOnly=false']"));
    }

    @Test
    void dashboardMarksLabelsWithOnlyZeroExecutorAgentsAsUnserved(JenkinsRule j) throws Exception {
        var disabled = j.createSlave("no-executors", "offline-only", null);
        disabled.setNumExecutors(0);
        job(j, "build-offline", "offline-only");

        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setJavaScriptEnabled(false);
        HtmlPage page = wc.goTo("labelsdashboard/");
        DomElement row = page.getFirstByXPath("//tr[td[@class='label']/a='offline-only']");
        assertNotNull(row);
        DomElement count = row.getFirstByXPath("./td[5]");
        assertNotNull(count);
        assertEquals("0", count.asNormalizedText());
        assertFalse(row.getByXPath(
                        ".//*[@tooltip='Label not served by any agent or cloud. You should verify your configuration.']")
                .isEmpty());
    }

    @Test
    void labelsDashboardWithNothingToReport(JenkinsRule j) throws Exception {
        j.jenkins.setMode(Node.Mode.EXCLUSIVE);
        String text = pageText(j, "labelsdashboard/");
        assertContainsAll(
                text,
                "Note: all agents are in exclusive mode.",
                "There are no orphaned jobs. Well done with your configuration!",
                "There are no single-agent jobs. Well done with your configuration!",
                "There are no jobs with no defined label.");
        assertNoRawKey(text);
    }

    @Test
    void condensedLabelPageUsesListStyleForEachJobGroup(JenkinsRule j) throws Exception {
        populate(j);
        GlobalSettings.get().setDetailedView(false);
        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setJavaScriptEnabled(false);
        HtmlPage page = wc.goTo("label/linux/linkedjobs");
        assertFalse(
                page.getByXPath("//table[contains(@class,'llj-datatable')]//a[text()='build-linux']")
                        .isEmpty(),
                "build-linux");
        for (String job : List.of("target-linux", "param-linux")) {
            assertFalse(
                    page.getByXPath("//div[@class='llj__list']//a[text()='" + job + "']")
                            .isEmpty(),
                    job);
        }
    }

    @Test
    void matchingNodeCountExcludesAgentsWithoutExecutors(JenkinsRule j) throws Exception {
        j.createSlave("ready", "linux", null);
        var disabled = j.createSlave("no-executors", "linux", null);
        disabled.setNumExecutors(0);
        job(j, "build-linux", "linux");
        activate(j.jenkins.getLabelAtom("linux"));
        GlobalSettings.get().setDetailedView(false);

        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setJavaScriptEnabled(false);
        HtmlPage page = wc.goTo("label/linux/linkedjobs");
        DomElement count = page.getFirstByXPath("//tr[td/a='build-linux']/td[4]");
        assertNotNull(count);
        assertEquals("1", count.asNormalizedText());
        assertEquals("1", count.getAttribute("data-order"));
    }

    @Test
    void labelLinkedJobsPage(JenkinsRule j) throws Exception {
        populate(j);
        String linux = pageText(j, "label/linux/linkedjobs");
        assertContainsAll(
                linux,
                "linux Linked Jobs",
                "Label \"linux\" is used by the following job(s)",
                "Jobs configured with linux",
                "Job configured with linux&&jdk",
                "Triggered jobs (triggering job(s)):",
                "Job(s) using this label as default value for a Label parameter:");
        assertFalse(linux.contains("&amp;"), "a label expression is escaped twice");
        assertNoRawKey(linux);

        String cloudy = pageText(j, "label/cloudy/linkedjobs");
        assertContainsAll(
                cloudy,
                "Provisioning clouds:",
                "No agents match this label",
                "No agents match this label expression",
                "Job configured with cloudy&&jdk");
        assertNoRawKey(cloudy);

        String solo = pageText(j, "label/solo/linkedjobs");
        assertContainsAll(solo, "Provisioning cloud:", "Job configured with solo");
        assertFalse(solo.contains("Provisioning clouds:"));

        String spare = pageText(j, "label/spare/linkedjobs");
        assertContainsAll(spare, "Label \"spare\" is not used by jobs");
        assertNoRawKey(spare);
    }

    @Test
    void cloudProvisionedLabelsDoNotShowNoAgentWarning(JenkinsRule j) throws Exception {
        j.jenkins.clouds.add(new TestCloud("dynamic-cloud", "cloud-only"));
        job(j, "cloud-job", "cloud-only");
        activate(j.jenkins.getLabelAtom("cloud-only"));

        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setJavaScriptEnabled(false);
        HtmlPage page = wc.goTo("label/cloud-only/linkedjobs");
        assertTrue(page.asNormalizedText().contains("dynamic-cloud"));
        assertTrue(page.getByXPath("//div[contains(@class, 'jenkins-alert-warning')]")
                .isEmpty());
    }

    @Test
    void computerLinkedJobsPage(JenkinsRule j) throws Exception {
        populate(j);
        String text = pageText(j, "computer/agent1/linkedjobs");
        assertContainsAll(
                text,
                "Linked Jobs",
                "Labels of agent1",
                "Linked jobs",
                "Jobs configured with linux",
                "Triggered jobs (triggering job(s)):",
                "Job(s) using this label as default value for a Label parameter:",
                "Exclusive jobs",
                "The following job(s) can run only on this node because of label (mis-)configuration,"
                        + " so you may have trouble if it goes down.",
                "By default value:");
        assertNoRawKey(text);
    }

    @Test
    void computerLinkedJobsPageForAnAgentWithoutLabels(JenkinsRule j) throws Exception {
        String text = pageText(j, "computer/(built-in)/linkedjobs");
        assertContainsAll(
                text,
                "This agent has no additional labels configured.",
                "Configure Label",
                "There are no jobs that are linked to this agent, based on label configuration.",
                "There are no single-agent jobs that can run only on this agent. Well done with your configuration!");
        assertNoRawKey(text);
    }

    @Test
    void agentWithoutAdditionalLabelsCanStillHaveLinkedJobs(JenkinsRule j) throws Exception {
        j.createSlave("solo-agent", "", null);
        job(j, "build-on-solo", "solo-agent");

        String text = pageText(j, "computer/solo-agent/linkedjobs");
        assertContainsAll(text, "This agent has no additional labels configured.", "build-on-solo");
        assertFalse(text.contains("no jobs can be linked to it"));
    }

    @Test
    void configureLinksRequirePermission(JenkinsRule j) throws Exception {
        job(j, "build-linux", "linux");
        job(j, "build-active", "active");
        activate(j.jenkins.getLabelAtom("active"));
        j.createSlave("agent", "", null);
        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        j.jenkins.setAuthorizationStrategy(new MockAuthorizationStrategy()
                .grant(Jenkins.ADMINISTER)
                .everywhere()
                .to("admin")
                .grant(Jenkins.READ, Item.READ)
                .everywhere()
                .to("reader", "agent-configurer")
                .grant(Computer.CONFIGURE)
                .everywhere()
                .to("agent-configurer"));

        for (String user : List.of("admin", "reader", "agent-configurer")) {
            JenkinsRule.WebClient wc = j.createWebClient().login(user);
            wc.getOptions().setThrowExceptionOnScriptError(false);
            HtmlPage dashboard = wc.goTo("labelsdashboard/");
            DomElement count = dashboard.getFirstByXPath("//tr[td[@class='label']/a='linux']/td[2]");
            assertNotNull(count);
            assertEquals("1", count.asNormalizedText());
            assertEquals(
                    user.equals("admin"),
                    !count.querySelectorAll("a[href$='/configure']").isEmpty());
            assertFalse(dashboard
                    .querySelectorAll("a[href$='/label/active/linkedjobs']")
                    .isEmpty());

            HtmlPage agent = wc.goTo("computer/agent/linkedjobs");
            assertEquals(
                    !user.equals("reader"),
                    !agent.querySelectorAll("a[href='../configure']").isEmpty());
        }
    }

    @Test
    void jobsAreListedInTables(JenkinsRule j) throws Exception {
        populate(j);
        GlobalSettings settings = GlobalSettings.get();
        settings.setDetailedView(false);
        settings.setDashboardOrphanedJobsDetailedView(false);

        String[] headers = {"Job Name", "Status", "Label Expression", "Matching Nodes", "Last Build"};

        String dashboard = tablesXml(j, "labelsdashboard/");
        assertContainsAll(dashboard, headers);
        assertContainsAll(dashboard, "build-nowhere", "build-unlabelled", "build-linux");

        String label = tablesXml(j, "label/linux/linkedjobs");
        assertContainsAll(label, headers);
        assertContainsAll(label, "build-linux", "build-linux-jdk");

        String computer = tablesXml(j, "computer/agent1/linkedjobs");
        assertContainsAll(computer, headers);
        assertContainsAll(computer, "build-linux", "build-linux-jdk");
    }

    /** The markup of every job table of a page, read without running scripts so DataTables leaves it as is. */
    private static String tablesXml(JenkinsRule j, String url) throws Exception {
        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setJavaScriptEnabled(false);
        HtmlPage page = wc.goTo(url);
        StringBuilder sb = new StringBuilder();
        for (DomElement table : page.getElementsByTagName("table")) {
            if (table.getAttribute("class").contains("llj-datatable")) {
                sb.append(table.asXml()).append('\n');
            }
        }
        return sb.toString();
    }

    @Test
    void labelConfigurePageOffersTheLinkedJobsPage(JenkinsRule j) throws Exception {
        j.jenkins.getLabelAtom("linux");
        String text = pageText(j, "label/linux/configure");
        assertContainsAll(text, "Activate plugin to list projects linked to this label");
    }

    @Test
    void managementPage(JenkinsRule j) throws Exception {
        String manage = pageText(j, "manage/");
        assertContainsAll(
                manage, "Label Linked Jobs", "Choose how the Linked Jobs pages and the Labels Dashboard list jobs.");

        String text = pageText(j, "manage/label-linked-jobs/");
        assertContainsAll(
                text,
                "Label Linked Jobs",
                "Configuration",
                "Linked Jobs - Detailed projects list",
                "Uncheck if you want to see a condensed list of the projects on the Linked Jobs pages",
                "Labels Dashboard - Detailed projects list",
                "Uncheck if you want to see condensed lists of jobs on the Labels Dashboard",
                "Labels Dashboard - Label-less jobs",
                "Check if you want to see the list of jobs with no labels on the Labels Dashboard",
                "List single-node/exclusive jobs",
                "Check if you want to see the jobs that can run on only one node"
                        + " (Labels Dashboard, Linked Jobs for nodes)",
                "Quick links",
                "Open Labels Dashboard",
                "Save",
                "Apply");
        assertNoRawKey(text);
    }

    /**
     * One agent ({@code agent1}: linux, jdk, spare), two clouds (both provision {@code cloudy}, one
     * also {@code solo}), and jobs on labels that are served, single-agent, cloud-only and unserved,
     * plus triggered jobs and jobs with a Label parameter default value.
     */
    static void populate(JenkinsRule j) throws Exception {
        j.createSlave("agent1", "linux jdk spare", null);
        j.jenkins.clouds.add(new TestCloud("cloud-a", "cloudy solo"));
        j.jenkins.clouds.add(new TestCloud("cloud-b", "cloudy"));

        job(j, "build-linux", "linux");
        job(j, "build-linux-jdk", "linux&&jdk");
        job(j, "build-cloudy", "cloudy");
        job(j, "build-cloudy-2", "cloudy");
        job(j, "build-cloudy-jdk", "cloudy&&jdk");
        job(j, "build-solo", "solo");
        job(j, "build-nowhere", "nowhere");
        job(j, "build-unlabelled", null);

        job(j, "target-linux", null);
        job(j, "target-nowhere", null);
        trigger(j, "trigger-linux", "target-linux", "linux");
        trigger(j, "trigger-nowhere", "target-nowhere", "nowhere");

        FreeStyleProject paramLinux = job(j, "param-linux", null);
        paramLinux.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "linux")));
        FreeStyleProject paramNowhere = job(j, "param-nowhere", null);
        paramNowhere.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "nowhere")));

        for (String name : new String[] {"linux", "cloudy", "solo", "spare"}) {
            activate(j.jenkins.getLabelAtom(name));
        }
    }

    private static FreeStyleProject job(JenkinsRule j, String name, String label) throws Exception {
        FreeStyleProject p = j.createFreeStyleProject(name);
        if (label != null) {
            p.setAssignedLabel(Label.parseExpression(label));
        }
        return p;
    }

    private static void trigger(JenkinsRule j, String name, String target, String label) throws Exception {
        FreeStyleProject p = job(j, name, null);
        p.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target, null, List.of(new NodeLabelBuildParameter("NODE", label)))));
    }

    /** Turns on the Linked Jobs page of a label, as the label configuration form does. */
    private static void activate(LabelAtom label) throws Exception {
        label.getProperties().add(new LabelExtension());
        Method update = LabelAtom.class.getDeclaredMethod("updateTransientActions");
        update.setAccessible(true);
        update.invoke(label);
    }

    /** The page title, the visible text and every tooltip, one per line, prefixed with {@code tooltip: }. */
    static String pageText(JenkinsRule j, String url) throws Exception {
        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setThrowExceptionOnScriptError(false);
        HtmlPage page = wc.goTo(url);
        StringBuilder sb = new StringBuilder(page.getTitleText()).append('\n');
        sb.append(page.asNormalizedText()).append('\n');
        Set<String> tooltips = new TreeSet<>();
        for (DomElement e : page.getDomElementDescendants()) {
            for (String attr : new String[] {"tooltip", "data-html-tooltip", "data-tooltip"}) {
                if (e.hasAttribute(attr)) {
                    tooltips.add(e.getAttribute(attr));
                }
            }
        }
        for (String tooltip : tooltips) {
            sb.append("tooltip: ").append(tooltip).append('\n');
        }
        return sb.toString();
    }

    private static void assertContainsAll(String text, String... expected) {
        List<String> missing = new ArrayList<>();
        for (String s : expected) {
            if (!text.contains(s)) {
                missing.add(s);
            }
        }
        assertTrue(missing.isEmpty(), "missing " + missing + " in:\n" + text);
    }

    private static void assertNoRawKey(String text) {
        Matcher m = RAW_KEY.matcher(text);
        assertFalse(m.find(), () -> "unresolved message key " + m.group() + " in:\n" + text);
    }

    /** A cloud that provisions nothing but claims the given labels, so the pages list it. */
    public static class TestCloud extends Cloud {
        private String labelString;
        private final transient Map<String, Integer> checks = new ConcurrentHashMap<>();

        void assertNoDuplicateChecks() {
            checks.forEach((label, count) -> assertEquals(1, count, name + " / " + label));
        }

        TestCloud(String name, String labelString) {
            super(name);
            this.labelString = labelString;
        }

        @Override
        public boolean canProvision(CloudState state) {
            return canProvision(state.getLabel());
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvision(Label label) {
            if (label == null) {
                return false;
            }
            checks.merge(label.getName(), 1, Integer::sum);
            return label.matches(Label.parse(labelString));
        }

        @Override
        public Collection<NodeProvisioner.PlannedNode> provision(CloudState state, int excessWorkload) {
            return Collections.emptyList();
        }

        @TestExtension
        public static class DescriptorImpl extends Descriptor<Cloud> {}
    }
}
