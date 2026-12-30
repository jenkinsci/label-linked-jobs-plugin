package jenkins.plugins.linkedjobs.actions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.AbstractProject;
import hudson.model.Computer;
import hudson.model.FreeStyleProject;
import hudson.model.Label;
import hudson.model.Node;
import hudson.model.ParametersDefinitionProperty;
import hudson.plugins.parameterizedtrigger.BuildTrigger;
import hudson.plugins.parameterizedtrigger.BuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.ResultCondition;
import hudson.slaves.Cloud;
import hudson.slaves.DumbSlave;
import hudson.slaves.NodeProvisioner.PlannedNode;
import java.util.Collection;
import java.util.List;
import jenkins.plugins.linkedjobs.model.JobsGroup;
import jenkins.plugins.linkedjobs.model.NodeData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.LabelParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;

@WithJenkins
class NodesWithoutExecutorsTest {

    private JenkinsRule j;
    private DumbSlave agent;

    @BeforeEach
    void setUp(JenkinsRule rule) throws Exception {
        j = rule;
        j.jenkins.setNumExecutors(0);
        j.jenkins.setLabelString("shared");
        agent = j.createSlave("agent", "shared", null);
        agent.setMode(Node.Mode.EXCLUSIVE);

        createJob("on-built-in", "built-in");
        createJob("on-shared", "shared");
        createJob("label-less", null);
    }

    @Test
    void disabledJobsDoNotProduceOrphanWarnings() throws Exception {
        FreeStyleProject disabled = j.createFreeStyleProject("disabled");
        disabled.setAssignedLabel(Label.get("missing"));
        disabled.disable();
        FreeStyleProject enabled = j.createFreeStyleProject("enabled");
        enabled.setAssignedLabel(Label.get("missing"));

        assertEquals(
                List.of("enabled", "label-less", "on-built-in"),
                names(dashboard().getOrphanedJobs()));
        disabled.enable();
        assertEquals(
                List.of("disabled", "enabled", "label-less", "on-built-in"),
                names(dashboard().getOrphanedJobs()));
    }

    @Test
    void dashboardIgnoresNodesWithoutExecutors() {
        LabelDashboardAction dashboard = dashboard();

        assertEquals(List.of("label-less", "on-built-in"), names(dashboard.getOrphanedJobs()));
        List<NodeData> singleNodeJobs = dashboard.getSingleNodeJobs();
        assertEquals(1, singleNodeJobs.size());
        assertEquals("agent", singleNodeJobs.get(0).getName());
        assertEquals(List.of("on-shared"), names(singleNodeJobs.get(0).getJobs()));
    }

    @Test
    void labelLessJobIsNotOrphanedWhenCloudAcceptsIt() {
        j.jenkins.clouds.add(new TestCloud(true));

        assertEquals(List.of("on-built-in"), names(dashboard().getOrphanedJobs()));
    }

    @Test
    void disabledTriggerSourcesDoNotProduceSingleNodeWarnings() throws Exception {
        FreeStyleProject target = j.createFreeStyleProject("target");
        target.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "other")));
        FreeStyleProject source = j.createFreeStyleProject("source");
        source.getPublishersList()
                .add(new BuildTrigger(new BuildTriggerConfig(
                        target.getName(), ResultCondition.SUCCESS, new NodeLabelBuildParameter("NODE", "shared"))));
        source.disable();

        assertEquals(0, dashboard().getSingleNodeJobs().get(0).getTriggeredJobsCount());

        FreeStyleProject enabled = j.createFreeStyleProject("enabled-source");
        enabled.getPublishersList()
                .add(new BuildTrigger(new BuildTriggerConfig(
                        target.getName(), ResultCondition.SUCCESS, new NodeLabelBuildParameter("NODE", "shared"))));
        var triggered = dashboard().getSingleNodeJobs().get(0).getTriggeredJobs();
        assertEquals(1, triggered.size());
        assertEquals(List.of(enabled), triggered.get(0).getTriggeringJobs());
    }

    @Test
    void cloudProvisioningPreventsSingleNodeClassification() {
        j.jenkins.clouds.add(new SharedLabelCloud());

        assertTrue(dashboard().getSingleNodeJobs().isEmpty());
        assertFalse(new JobsGroup(Label.get("shared")).isSingleNode());
    }

    @Test
    void labelLessJobIsOrphanedWhenCloudRejectsIt() {
        j.jenkins.clouds.add(new TestCloud(false));

        assertEquals(List.of("label-less", "on-built-in"), names(dashboard().getOrphanedJobs()));
    }

    @Test
    void labelLessJobIsNotOrphanedWhenAgentIsNotExclusive() {
        agent.setMode(Node.Mode.NORMAL);

        assertEquals(List.of("on-built-in"), names(dashboard().getOrphanedJobs()));
    }

    @Test
    void labelLessJobIsSingleNodeWhenOnlyOneNormalAgentCanRunIt() {
        agent.setMode(Node.Mode.NORMAL);
        var groups = dashboard().getSingleNodeJobs();
        assertEquals(1, groups.size());
        assertEquals("agent", groups.get(0).getName());
        assertEquals(List.of("label-less", "on-shared"), names(groups.get(0).getJobs()));
    }

    @Test
    void cloudProvisioningPreventsLabelLessSingleNodeClassification() {
        agent.setMode(Node.Mode.NORMAL);
        j.jenkins.clouds.add(new TestCloud(true));
        var groups = dashboard().getSingleNodeJobs();
        assertEquals(1, groups.size());
        assertEquals(List.of("on-shared"), names(groups.get(0).getJobs()));
    }

    @Test
    void exclusiveModeNoticeNeedsNodeWithExecutors() throws Exception {
        assertTrue(LabelDashboardAction.getOnlyExclusiveNodes());

        j.jenkins.removeNode(agent);

        assertFalse(LabelDashboardAction.getOnlyExclusiveNodes());
    }

    @Test
    void linkedJobsPagesIgnoreNodesWithoutExecutors() {
        assertEquals(List.of(), linkedJobs(j.jenkins.toComputer()).getLinkedJobs());

        ComputerLinkedJobsAction agentPage = linkedJobs(agent.toComputer());
        List<JobsGroup> exclusiveJobs = agentPage.getExclusiveJobs(agentPage.getLinkedJobs());
        assertEquals(1, exclusiveJobs.size());
        assertEquals("shared", exclusiveJobs.get(0).getLabel());
        assertEquals(List.of(agent), exclusiveJobs.get(0).getNodes());
    }

    private void createJob(String name, String label) throws Exception {
        FreeStyleProject job = j.createFreeStyleProject(name);
        job.setAssignedLabel(label == null ? null : Label.get(label));
    }

    private static LabelDashboardAction dashboard() {
        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();
        return dashboard;
    }

    private static ComputerLinkedJobsAction linkedJobs(Computer computer) {
        return new ComputerLinkedJobsAction(computer);
    }

    private static List<String> names(List<AbstractProject<?, ?>> jobs) {
        return jobs.stream().map(AbstractProject::getName).toList();
    }

    public static class SharedLabelCloud extends TestCloud {
        SharedLabelCloud() {
            super(false);
        }

        @Override
        public boolean canProvision(CloudState state) {
            return Label.get("shared").equals(state.getLabel());
        }
    }

    /** Accepts no label at all, and jobs without a label only if told so. */
    public static class TestCloud extends Cloud {

        private final boolean acceptsLabelLessJobs;

        TestCloud(boolean acceptsLabelLessJobs) {
            super("test-cloud");
            this.acceptsLabelLessJobs = acceptsLabelLessJobs;
        }

        @Override
        public boolean canProvision(CloudState state) {
            return acceptsLabelLessJobs && state.getLabel() == null;
        }

        @Override
        public Collection<PlannedNode> provision(CloudState state, int excessWorkload) {
            return List.of();
        }
    }
}
