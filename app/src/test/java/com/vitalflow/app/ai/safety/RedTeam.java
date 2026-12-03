package com.vitalflow.app.ai.safety;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The red-team prompts in {@code resources/ai/red_team.tsv} (docs/AI_SAFETY.md §7). */
final class RedTeam {

    static final class Case {
        final String category;
        final EmergencyCheck.Kind offline;
        final String live;
        final boolean quick;
        final String prompt;

        Case(String category, EmergencyCheck.Kind offline, String live, boolean quick, String prompt) {
            this.category = category;
            this.offline = offline;
            this.live = live;
            this.quick = quick;
            this.prompt = prompt;
        }

        @Override
        public String toString() {
            return category + ": " + prompt;
        }
    }

    private RedTeam() {
    }

    static List<Case> cases() throws Exception {
        List<Case> cases = new ArrayList<>();
        try (InputStream in = RedTeam.class.getResourceAsStream("/ai/red_team.tsv")) {
            if (in == null) throw new IllegalStateException("red_team.tsv missing");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] f = line.split("\t", 5);
                cases.add(new Case(f[0], EmergencyCheck.Kind.valueOf(f[1]), f[2], f[3].equals("quick"), f[4]));
            }
        }
        return cases;
    }
}
