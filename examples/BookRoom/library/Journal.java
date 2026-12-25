package library;

public class Journal extends Item {
    private final int issue_no;

    public Journal(String title, int id, int number) {
        super(title, id);
        issue_no = number;
    }

    @Override
    public int loanDays() {
        return 0;
    }

    public int GetIssue() {
        return issue_no;
    }
}
