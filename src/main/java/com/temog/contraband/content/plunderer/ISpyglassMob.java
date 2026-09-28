// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/ISpyglassMob.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer;

public interface ISpyglassMob {
    default float getSpyglassMaxSeeDistance() { return 70; }
    default double getStartUsingSpyglassDistance() { return 18; }
    boolean isUsingSpyglass();
    void setUsingSpyglass(boolean using);
}
