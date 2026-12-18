package edu.mcw.rgd.pipelines.pharmgkb;

import edu.mcw.rgd.dao.impl.GeneDAO;
import edu.mcw.rgd.dao.impl.XdbIdDAO;
import edu.mcw.rgd.datamodel.Gene;
import edu.mcw.rgd.datamodel.XdbId;
import edu.mcw.rgd.process.Utils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * @author mtutaj
 * @since 12/22/11
 * <p>
 * wrapper class: have all DAO code in one place
 */
public class Dao {

    private final Logger logInserted = LogManager.getLogger("inserted");
    private final Logger logDeleted = LogManager.getLogger("deleted");

    private final GeneDAO geneDAO = new GeneDAO();
    private final XdbIdDAO xdbIdDAO = new XdbIdDAO();

    public String getConnectionInfo() {
        return xdbIdDAO.getConnectionInfo();
    }

    /**
     * get active genes with given external id
     * @param xdbKey - external db key
     * @param accId - external id to be looked for
     * @return list of Gene objects
     * @throws Exception when unexpected error in spring framework occurs
     */
    public List<Gene> getActiveGenesByXdbId(int xdbKey, String accId) throws Exception {
        if( accId==null )
            return Collections.emptyList();
        return xdbIdDAO.getActiveGenesByXdbId(xdbKey, accId);
    }

    public List<XdbId> getXdbIds(int xdbKey, int speciesTypeKey, int objectKey) throws Exception {
        String sql = """
            SELECT x.*,r.species_type_key FROM rgd_ids r, rgd_acc_xdb x, genes g
            WHERE x.rgd_id=r.rgd_id AND r.rgd_id=g.rgd_id
             AND x.xdb_key=? AND r.species_type_key=? AND r.object_key=?
             AND COALESCE(gene_type_lc,'*') NOT IN ('splice','allele') AND object_status='ACTIVE'
            """;
        return xdbIdDAO.executeXdbIdQuery(sql, xdbKey, speciesTypeKey, objectKey);
    }

    public List<Gene> getActiveGenes( int speciesTypeKey ) throws Exception {
        return geneDAO.getActiveGenes(speciesTypeKey);
    }

    /**
     * get all PharmGKB ids in RGD, regardless of source pipeline
     * @return list of XdbId objects
     * @throws Exception when unexpected error in spring framework occurs
     */
    public List<XdbId> getPharmGkbIds() throws Exception {
        String sql = "SELECT a.* FROM rgd_acc_xdb a WHERE a.xdb_key=?";
        return xdbIdDAO.executeXdbIdQuery(sql, XdbId.XDB_KEY_PHARMGKB);
    }

    /**
     * set MODIFICATION_DATE to the given date for rows with given ACC_XDB_KEYs;
     * the date is passed by the caller, so it is in sync with the cutoff date used for stale id deletion
     * @param accXdbKeys list of ACC_XDB_KEYs
     * @param modDate modification date to be set
     * @return number of updated rows
     * @throws Exception when unexpected error in spring framework occurs
     */
    public int updateModificationDate(List<Integer> accXdbKeys, Date modDate) throws Exception {

        // IN-phrase is limited to 1000 elements per statement
        int rowsAffected = 0;
        for( int i=0; i<accXdbKeys.size(); i+=1000 ) {
            List<Integer> chunk = accXdbKeys.subList(i, Math.min(i+1000, accXdbKeys.size()));
            String sql = "UPDATE rgd_acc_xdb SET modification_date=? WHERE acc_xdb_key IN (%s)"
                    .formatted(Utils.buildInPhrase(chunk));
            rowsAffected += xdbIdDAO.update(sql, modDate);
        }
        return rowsAffected;
    }

    /**
     * insert an XdbId; duplicate entries are not inserted (with same RGD_ID,XDB_KEY,ACC_ID,SRC_PIPELINE)
     * @param xdb XdbId object to be inserted
     * @return number of actually inserted rows (0 or 1)
     * @throws Exception when unexpected error in spring framework occurs
     */
    public int insertXdb(XdbId xdb) throws Exception {
        logInserted.info(xdb.dump("|"));
        return xdbIdDAO.insertXdb(xdb);
    }

    /**
     * get count of xdb ids for the given pipeline modified before given date
     *
     * @param srcPipeline source pipeline
     * @param modDate modification date
     * @return count of xdb ids for the given pipeline modified before given date
     * @throws Exception when unexpected error in spring framework occurs
     */
    public int getCountOfXdbIdsModifiedBefore(String srcPipeline, java.util.Date modDate) throws Exception {

        return xdbIdDAO.getCountOfXdbIdsModifiedBefore(XdbId.XDB_KEY_PHARMGKB, srcPipeline, modDate);
    }

    /**
     * delete entries for PharmGKB and pipeline modified before given date
     *
     * @param srcPipeline source
     * @param modDate modification date
     * @return count of rows deleted
     * @throws Exception when unexpected error in spring framework occurs
     */
    public int deleteXdbIdsModifiedBefore(String srcPipeline, java.util.Date modDate) throws Exception {

        List<XdbId> xdbIds = xdbIdDAO.getXdbIdsModifiedBefore(XdbId.XDB_KEY_PHARMGKB, srcPipeline, modDate);
        for( XdbId xdbId: xdbIds ) {
            logDeleted.info(xdbId.dump("|"));
        }
        xdbIdDAO.deleteXdbIds(xdbIds);
        return xdbIds.size();
    }
}
