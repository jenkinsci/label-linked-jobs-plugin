package jenkins.plugins.linkedjobs.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import hudson.model.Label;
import hudson.slaves.Cloud;
import hudson.slaves.NodeProvisioner.PlannedNode;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class LabelAtomDataTest {

    @Test
    void countsCloudsUsingCloudState(JenkinsRule j) {
        var label = j.jenkins.getLabelAtom("cloud-label");
        j.jenkins.clouds.add(new StateAwareCloud());
        assertEquals(1, new LabelAtomData(label).getCloudsCount());
        assertEquals(0, new LabelAtomData(j.jenkins.getLabelAtom("other-label")).getCloudsCount());
    }

    public static class StateAwareCloud extends Cloud {
        StateAwareCloud() {
            super("state-aware");
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvision(Label label) {
            return false;
        }

        @Override
        public boolean canProvision(CloudState state) {
            return state.getLabel() != null
                    && "cloud-label".equals(state.getLabel().getName());
        }

        @Override
        public Collection<PlannedNode> provision(CloudState state, int excessWorkload) {
            return List.of();
        }
    }
}
