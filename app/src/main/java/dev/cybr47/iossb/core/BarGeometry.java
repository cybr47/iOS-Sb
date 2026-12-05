package dev.cybr47.iossb.core;

public final class BarGeometry {
    private BarGeometry() {}

    public record Notifications(int count, int step, boolean overflow, int width) {}

    public static Notifications notifications(int room, int eligible, int idealStep,
                                              int minStep, int dotWidth) {
        for (int count = Math.min(3, eligible); count >= 0; count--) {
            boolean dot = eligible > count;
            int iconSpace = room - (dot ? dotWidth : 0);
            if (iconSpace < count * minStep) continue;
            int step = count == 0 ? idealStep : Math.min(idealStep, iconSpace / count);
            return new Notifications(count, step, dot, count * step + (dot ? dotWidth : 0));
        }
        return new Notifications(0, idealStep, false, 0);
    }

    public record SystemIcons(int left, int right, boolean dotOnLeft, boolean dotOnRight) {
        public int count() {
            return left + right;
        }
    }

    public static SystemIcons systemIcons(int leftRoom, int rightRoom, int total,
                                          int step, int dotWidth) {
        int maxLeft = Math.min(total, Math.max(0, leftRoom / step));
        int maxRight = Math.min(total, Math.max(0, rightRoom / step));
        SystemIcons best = new SystemIcons(0, 0, false, false);
        int bestScore = -1;
        for (int left = 0; left <= maxLeft; left++) {
            for (int right = 0; right <= Math.min(total - left, maxRight); right++) {
                boolean overflow = left + right < total;
                int leftSpare = leftRoom - left * step;
                int rightSpare = rightRoom - right * step;
                boolean dotRight = overflow && rightSpare >= dotWidth;
                boolean dotLeft = overflow && !dotRight && leftSpare >= dotWidth;
                int score = (left + right) * 1000 + (dotLeft || dotRight ? 100 : 0)
                        - Math.abs(left - right) * 2 + (right >= left ? 1 : 0);
                if (score > bestScore) {
                    best = new SystemIcons(left, right, dotLeft, dotRight);
                    bestScore = score;
                }
            }
        }
        return best;
    }
}
