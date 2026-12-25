package library;

// 演示样本，保留一个不符合常量命名约定的字段。
public class Book extends Item implements Borrowable {
    private static final int maxDays = 30;
    private String reader;

    public Book(String title, int id) {
        super(title, id);
    }

    @Override
    public int loanDays() {
        return maxDays;
    }

    @Override
    public boolean borrow(String reader) {
        if (this.reader != null || reader.isBlank()) {
            return false;
        }
        this.reader = reader;
        return true;
    }

    @Override
    public void giveBack() {
        reader = null;
    }
}
