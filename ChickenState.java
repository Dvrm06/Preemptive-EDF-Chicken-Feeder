public enum ChickenState {
    FULL("FULL"),
    EATING("EATING"),
    HUNGRY("HUNGRY"),
    DEAD("DEAD");

    private final String label;

    ChickenState(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}