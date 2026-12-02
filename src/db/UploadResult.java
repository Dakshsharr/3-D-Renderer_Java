package db;

/** The outcome of an upload: the stored model, and whether it was already in the library. */
public final class UploadResult {

    private final ModelRecord model;
    private final boolean alreadyInLibrary;

    public UploadResult(ModelRecord model, boolean alreadyInLibrary) {
        this.model = model;
        this.alreadyInLibrary = alreadyInLibrary;
    }

    public ModelRecord getModel() { return model; }
    public boolean isAlreadyInLibrary() { return alreadyInLibrary; }
}
