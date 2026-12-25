package library;

public class Locker implements Borrowable {
    private String owner;
    private boolean occupied;

    @Override
    public boolean borrow(String reader) {
        if (occupied || reader.isBlank()) {
            return false;
        }
        owner = reader;
        occupied = true;
        return true;
    }

    @Override
    public void giveBack() {
        owner = null;
        occupied = false;
    }
}
