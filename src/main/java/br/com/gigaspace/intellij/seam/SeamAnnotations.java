package br.com.gigaspace.intellij.seam;

/** Nomes qualificados das anotacoes do Seam 2.x usadas pelo plugin. */
public final class SeamAnnotations {
    private static final String P = "org.jboss.seam.annotations.";

    public static final String NAME = P + "Name";
    public static final String ROLE = P + "Role";
    public static final String ROLES = P + "Roles";
    public static final String FACTORY = P + "Factory";
    public static final String IN = P + "In";
    public static final String OUT = P + "Out";
    public static final String LOGGER = P + "Logger";
    public static final String CREATE = P + "Create";
    public static final String DESTROY = P + "Destroy";
    public static final String OBSERVER = P + "Observer";
    public static final String UNWRAP = P + "Unwrap";
    public static final String REQUEST_PARAMETER = P + "web.RequestParameter";
    public static final String DATA_MODEL = P + "datamodel.DataModel";
    public static final String DATA_MODEL_SELECTION = P + "datamodel.DataModelSelection";
    public static final String DATA_MODEL_SELECTION_INDEX = P + "datamodel.DataModelSelectionIndex";

    private SeamAnnotations() {
    }
}
