/*
 * Holds one file and a count so the review can rank files that lack a provider version.
 * The highest count is the file the version fix should edit first.
 */
package net.terraarch;

import com.javanut.terraform.structure.StructureDataFile;

public class ProviderFileVersionDTO implements Comparable<ProviderFileVersionDTO>{

	public final StructureDataFile sdr;
	public final long count;
	
	public ProviderFileVersionDTO(StructureDataFile sdr, long count) {
		this.sdr = sdr;
		this.count = count;
	}

	@Override
	public int compareTo(ProviderFileVersionDTO that) {
		return Long.compare(that.count, count);
	}
	
}
