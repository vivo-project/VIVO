package edu.cornell.mannlib.vivo.orcid.export;

public class ExportResult {

    private int pushed;

    private int skipped;

    private int failed;

    public void recordPushed() {
        pushed++;
    }

    public void recordSkipped() {
        skipped++;
    }

    public void recordFailed(int count) {
        failed += count;
    }

    public int getPushed() {
        return pushed;
    }

    public int getSkipped() {
        return skipped;
    }

    public int getFailed() {
        return failed;
    }

    @Override
    public String toString() {
        return pushed + " pushed, " + skipped + " skipped, " + failed + " failed";
    }
}
