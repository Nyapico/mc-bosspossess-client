package net.domcraft.bosspossess;

import java.util.List;

/** サーバーから届いた状態。受信後の描画中に内容が変わらないようコピーする。 */
public record PossessionState(boolean active, String boss, List<Skill> skills) {
    public static final PossessionState INACTIVE = new PossessionState(false, "", List.of());

    public PossessionState {
        if (!active) {
            boss = "";
            skills = List.of();
        } else {
            if (boss == null || skills == null || skills.stream().anyMatch(skill -> skill == null)) {
                throw new IllegalArgumentException("ボス名またはスキル情報がありません。");
            }
            skills = List.copyOf(skills);
        }
    }

    /** group はホイールの分類（0.2.0）。古いサーバーから届いたときは空。 */
    public record Skill(String name, double cd, double left, String group) {
        public Skill {
            if (name == null || !Double.isFinite(cd) || !Double.isFinite(left) || cd < 0 || left < 0) {
                throw new IllegalArgumentException("スキル情報が不正です。");
            }
            group = group == null ? "" : group;
        }

        public double remainingSeconds(double elapsedSeconds) {
            return Math.max(0.0, left - elapsedSeconds);
        }
    }
}
