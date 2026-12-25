package library;

public interface Borrowable {
    boolean borrow(String reader);
    void giveBack();
}
