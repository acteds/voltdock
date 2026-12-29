package io.github.acteds.voltdock.profile;

import java.io.IOException;

/** Four settings stored together as a local percentage-mode charging profile. */
public final class CareProfile {
    public final int lower, upper, resume, pause;

    public CareProfile(int lower, int upper, int resume, int pause) {
        this.lower = lower;
        this.upper = upper;
        this.resume = resume;
        this.pause = pause;
    }

    public static void validateCapacity(int lower, int upper) throws IOException {
        if (lower < 5 || lower >= upper || upper > 100)
            throw new IOException("恢复电量须在 5% 及以上并低于暂停电量，上限为 100%。");
    }

    public static void validateTemperature(int resume, int pause) throws IOException {
        if (pause < 35 || pause > 50 || resume < 1 || resume >= pause)
            throw new IOException("暂停温度可设为 35–50°C，恢复温度必须为较低的正整数。");
    }

    public void validate() throws IOException {
        validateCapacity(lower, upper);
        validateTemperature(resume, pause);
    }

    public String describe() {
        return lower + "–" + upper + "% · " + resume + "–" + pause + " °C";
    }

    public String encode() {
        return lower + "," + upper + "," + resume + "," + pause;
    }

    public static CareProfile decode(String saved) {
        if (saved == null || !saved.matches("[0-9]{1,3}(,[0-9]{1,3}){3}")) return null;
        String[] n = saved.split(",");
        CareProfile profile = new CareProfile(Integer.parseInt(n[0]), Integer.parseInt(n[1]),
                Integer.parseInt(n[2]), Integer.parseInt(n[3]));
        try {
            profile.validate();
            return profile;
        } catch (IOException invalid) {
            return null;
        }
    }
}
