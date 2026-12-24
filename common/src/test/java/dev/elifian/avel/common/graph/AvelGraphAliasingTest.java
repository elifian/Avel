package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.pipeline;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Textures shared by several resources must never hold two of them alive at once. */
class AvelGraphAliasingTest {
    private static final List<String> FORMATS = List.of("RGBA16F", "RGBA8");
    private static final List<AvelGraphSize> SIZES = List.of(AvelGraphSize.RENDER, new AvelGraphSize.Scaled(0.5f, 0.5f));

    @Test
    void sharedTexturesNeverOverlapLiveRanges() {
        Random random = new Random(20261212L);
        int shared = 0;
        for (int i = 0; i < 300; i++) shared += checkPipeline(randomPipeline(random));
        assertTrue(shared > 50, "only " + shared + " resources shared a texture");
    }

    /** Checks one plan and returns how many resources share a texture with another. */
    private static int checkPipeline(AvelGraphPipeline pipeline) {
        AvelFramePlan plan = compile(pipeline);
        int resources = plan.resources().size();
        int[] first = new int[resources];
        int[] last = new int[resources];
        Arrays.fill(first, Integer.MAX_VALUE);
        Arrays.fill(last, -1);
        for (int step = 0; step < plan.steps().size(); step++) {
            for (int resource : touched(plan.steps().get(step))) {
                first[resource] = Math.min(first[resource], step);
                last[resource] = Math.max(last[resource], step);
            }
        }
        int shared = 0;
        for (int a = 0; a < resources; a++) {
            AvelPlanResource planResource = plan.resources().get(a);
            for (int texture : planResource.textures()) assertEquals(planResource.definition().allocation(), plan.textures().get(texture).allocation());
            boolean isShared = false;
            for (int b = 0; b < resources; b++) {
                if (a == b || !sharesTexture(plan.resources().get(a), plan.resources().get(b))) continue;
                isShared = true;
                assertFalse(first[a] <= last[b] && first[b] <= last[a], planResource.id() + " and " + plan.resources().get(b).id() + " overlap");
                assertEquals(AvelPlanResource.Residency.SINGLE, planResource.residency());
            }
            if (isShared) shared++;
        }
        return shared;
    }

    private static boolean sharesTexture(AvelPlanResource a, AvelPlanResource b) {
        for (int texture : a.textures()) {
            if (b.textures().contains(texture)) return true;
        }
        return false;
    }

    private static List<Integer> touched(AvelPlanStep step) {
        if (step instanceof AvelPlanStep.Clear clear) return clear.resources();
        List<Integer> resources = new ArrayList<>();
        for (AvelPlanAccess access : ((AvelPlanStep.Run) step).accesses()) resources.add(access.resource());
        return resources;
    }

    private static AvelGraphPipeline randomPipeline(Random random) {
        int count = 4 + random.nextInt(10);
        List<AvelGraphResource> resources = new ArrayList<>(List.of(output()));
        for (int i = 0; i < count; i++) {
            AvelGraphClear clear = random.nextBoolean() ? AvelGraphClear.TRANSPARENT : AvelGraphClear.DONT_CARE;
            resources.add(AvelGraphResource.Texture.of("r" + i, FORMATS.get(random.nextInt(FORMATS.size())), SIZES.get(random.nextInt(SIZES.size()))).withClear(clear));
        }
        List<AvelGraphNode> nodes = new ArrayList<>();
        List<String> written = new ArrayList<>();
        int nodeCount = 3 + random.nextInt(12);
        for (int i = 0; i < nodeCount; i++) {
            String target = "r" + random.nextInt(count);
            List<String> samples = new ArrayList<>();
            for (int j = random.nextInt(3); j > 0 && !written.isEmpty(); j--) {
                String sample = written.get(random.nextInt(written.size()));
                if (!samples.contains(sample)) samples.add(sample);
            }
            AvelGraphNode node = AvelGraphFixtures.screen("n" + i, samples, target);
            if (random.nextInt(4) == 0) node = node.withCondition(new AvelGraphCondition.Flag("f" + random.nextInt(2)));
            nodes.add(node);
            if (!written.contains(target)) written.add(target);
        }
        List<String> finalSamples = new ArrayList<>();
        for (String resource : written) {
            if (random.nextInt(3) == 0) finalSamples.add(resource);
        }
        nodes.add(AvelGraphFixtures.screen("final", finalSamples, OUTPUT));
        return pipeline(resources, nodes.toArray(new AvelGraphNode[0]));
    }
}
