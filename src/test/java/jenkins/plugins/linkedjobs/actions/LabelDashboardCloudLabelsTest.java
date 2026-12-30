package jenkins.plugins.linkedjobs.actions;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.slaves.Cloud;
import hudson.slaves.NodeProvisioner.PlannedNode;
import java.util.Collection;
import java.util.List;
import jenkins.plugins.linkedjobs.model.LabelAtomData;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class LabelDashboardCloudLabelsTest {

    @Test
    void cloudLabelsDoNotDuplicateNodeSelfLabels(JenkinsRule j) throws Exception {
        j.createSlave("agent-a", "linux", null);
        var cloudOnly = j.jenkins.getLabelAtom("cloud-only");
        j.jenkins.clouds.add(new TestCloud());

        var labels = new LabelDashboardAction()
                .getLabelsData().stream().map(LabelAtomData::getLabel).toList();

        assertTrue(labels.contains(cloudOnly.getDisplayName()));
        assertFalse(labels.contains("agent-a"));
    }

    public static class TestCloud extends Cloud {
        TestCloud() {
            super("test-cloud");
        }

        @Override
        public boolean canProvision(CloudState state) {
            return state.getLabel() != null
                    && List.of("agent-a", "cloud-only")
                            .contains(state.getLabel().getName());
        }

        @Override
        public Collection<PlannedNode> provision(CloudState state, int excessWorkload) {
            return List.of();
        }
    }
}
