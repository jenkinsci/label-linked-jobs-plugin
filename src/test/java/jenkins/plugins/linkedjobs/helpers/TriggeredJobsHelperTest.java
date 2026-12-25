package jenkins.plugins.linkedjobs.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.AbstractProject;
import hudson.model.FreeStyleProject;
import hudson.model.Label;
import hudson.model.ParametersDefinitionProperty;
import hudson.plugins.parameterizedtrigger.BlockableBuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.PredefinedBuildParameters;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import java.util.HashMap;
import java.util.List;
import jenkins.plugins.linkedjobs.model.TriggeredJob;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.LabelParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.NodeParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.node.AllNodeEligibility;

@WithJenkins
public class TriggeredJobsHelperTest {

    @Test
    public void testIsSupportedLabel() {
        assertTrue(TriggeredJobsHelper.isSupportedLabel("label_xyz"));
        assertTrue(TriggeredJobsHelper.isSupportedLabel("label_xyz $ bouh"));
        assertTrue(TriggeredJobsHelper.isSupportedLabel("label || label$"));
        assertFalse(TriggeredJobsHelper.isSupportedLabel(null));
        assertFalse(TriggeredJobsHelper.isSupportedLabel(" ${ MYMACRO } "));
        assertFalse(TriggeredJobsHelper.isSupportedLabel(" ${ MYMACRO, param=22 } "));
        assertFalse(TriggeredJobsHelper.isSupportedLabel(" $MYMACRO "));
        assertFalse(TriggeredJobsHelper.isSupportedLabel(" $_MYMACRO "));
        assertFalse(TriggeredJobsHelper.isSupportedLabel(" $myMACRO "));
        assertTrue(TriggeredJobsHelper.isSupportedLabel(" $ myMacro "));
        assertFalse(TriggeredJobsHelper.isSupportedLabel("$BUILDNUMBER"));
        // A macro after a literal dollar is still a macro; only a dollar followed by a name character starts one
        assertFalse(TriggeredJobsHelper.isSupportedLabel("a$ && $FOO"));
        assertTrue(TriggeredJobsHelper.isSupportedLabel("a$ && $ FOO"));
    }

    @Test
    void skipsMalformedPredefinedParametersAndProcessesTheNextParameter(JenkinsRule j) throws Exception {
        FreeStyleProject target = j.createFreeStyleProject("target");
        target.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "default")));
        FreeStyleProject source = j.createFreeStyleProject("source");
        source.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(),
                        null,
                        List.of(
                                new PredefinedBuildParameters("NODE=partial\nDIR=C:\\users\\build"),
                                new PredefinedBuildParameters("NODE=linux")))));

        HashMap<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> triggeredJobs = new HashMap<>();
        TriggeredJobsHelper.populateTriggeredJobs(triggeredJobs);

        assertFalse(triggeredJobs.containsKey(j.jenkins.getLabel("partial")));
        assertEquals(
                List.of(source),
                triggeredJobs.get(j.jenkins.getLabel("linux")).get(target).getTriggeringJobs());
    }

    @Test
    void testJobWithDuplicateDefaultLabels(JenkinsRule j) throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("example-job");

        job.addProperty(new ParametersDefinitionProperty(
                new LabelParameterDefinition("LABEL_1", "", "foo"),
                new LabelParameterDefinition("LABEL_2", "", "foo")));

        HashMap<Label, List<AbstractProject<?, ?>>> jobsByDefaultLabel = new HashMap<>();

        TriggeredJobsHelper.populateJobsWithLabelDefaultValue(jobsByDefaultLabel);

        assertEquals(List.of(job), jobsByDefaultLabel.get(j.jenkins.getLabel("foo")));
    }

    @Test
    void testJobWithDifferentDefaultLabels(JenkinsRule j) throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("example-job");

        job.addProperty(new ParametersDefinitionProperty(
                new LabelParameterDefinition("LABEL_1", "", "foo"),
                new LabelParameterDefinition("LABEL_2", "", "bar")));

        HashMap<Label, List<AbstractProject<?, ?>>> jobsByDefaultLabel = new HashMap<>();

        TriggeredJobsHelper.populateJobsWithLabelDefaultValue(jobsByDefaultLabel);

        assertEquals(List.of(job), jobsByDefaultLabel.get(j.jenkins.getLabel("foo")));
        assertEquals(List.of(job), jobsByDefaultLabel.get(j.jenkins.getLabel("bar")));
    }

    @Test
    void testDifferentJobsWithSameDefaultLabel(JenkinsRule j) throws Exception {
        FreeStyleProject firstJob = j.createFreeStyleProject("first-job");
        FreeStyleProject secondJob = j.createFreeStyleProject("second-job");

        firstJob.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("LABEL", "", "foo")));

        secondJob.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("LABEL", "", "foo")));

        HashMap<Label, List<AbstractProject<?, ?>>> jobsByDefaultLabel = new HashMap<>();

        TriggeredJobsHelper.populateJobsWithLabelDefaultValue(jobsByDefaultLabel);

        List<AbstractProject<?, ?>> jobs = jobsByDefaultLabel.get(j.jenkins.getLabel("foo"));

        assertEquals(2, jobs.size());
        assertTrue(jobs.contains(firstJob));
        assertTrue(jobs.contains(secondJob));
    }

    @Test
    void testJobWithNodeParameterDefaultAgents(JenkinsRule j) throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("example-job");
        List<String> agents = List.of("agent1", "my agent");

        job.addProperty(new ParametersDefinitionProperty(new NodeParameterDefinition(
                "NODE", "", agents, agents, "multiSelectionDisallowed", new AllNodeEligibility())));

        HashMap<Label, List<AbstractProject<?, ?>>> jobsByDefaultLabel = new HashMap<>();

        TriggeredJobsHelper.populateJobsWithLabelDefaultValue(jobsByDefaultLabel);

        assertEquals(List.of(job), jobsByDefaultLabel.get(j.jenkins.getLabelAtom("agent1")));
        assertEquals(List.of(job), jobsByDefaultLabel.get(j.jenkins.getLabelAtom("my agent")));
    }
}
