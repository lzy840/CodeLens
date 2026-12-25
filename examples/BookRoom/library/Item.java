package library;

/** 馆藏资源共有的编号和标题。 */
public abstract class Item {
    private final String title;
    protected int itemId;

    protected Item(String title, int id) {
        this.title = title;
        this.itemId = id;
    }

    public String getTitle() {
        return title;
    }

    public abstract int loanDays();
}
