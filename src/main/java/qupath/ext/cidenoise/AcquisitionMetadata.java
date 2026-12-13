package qupath.ext.cidenoise;

import loci.formats.tiff.TiffParser;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import qupath.lib.images.servers.ImageServer;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Merge optical parameters into the writer's OME XML without copying source pixels or file references. */
final class AcquisitionMetadata {
    private static final org.slf4j.Logger logger = LoggerFactory.getLogger(AcquisitionMetadata.class);
    private static final String XML = "OME/METADATA.ome.xml";
    private final Document source;

    private AcquisitionMetadata(Document source) { this.source = source; }

    static AcquisitionMetadata read(ImageServer<?> server) {
        try {
            var uris = server.getURIs();
            if (uris.size()!=1 || !"file".equalsIgnoreCase(uris.iterator().next().getScheme())) return null;
            var path = Path.of(uris.iterator().next());
            String xml = null;
            if ("CI HCS".equals(server.getServerType())) {
                var bridge = server.getClass().getClassLoader().loadClass("qupath.ext.cihcs.HcsServerBuilder");
                xml = (String)bridge.getMethod("acquisitionXml",ImageServer.class).invoke(null,server);
            } else if (Files.isDirectory(path)) {
                if (Files.isRegularFile(path.resolve(XML))) xml = Files.readString(path.resolve(XML));
            } else {
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".tif") || name.endsWith(".tiff")) {
                    var side = path.resolveSibling(path.getFileName().toString().replaceFirst("(?i)\\.ome\\.tiff?$",".ome"));
                    if (!side.equals(path) && Files.isRegularFile(side)) xml = Files.readString(side);
                    else try (var parser = new TiffParser(path.toString())) { xml = parser.getComment(); }
                }
                // A TIFF ImageDescription may contain truncated vendor XML. Only
                // parse complete OME documents directly. Ask Bio-Formats otherwise.
                if (xml == null || !xml.contains("<OME") || !xml.contains("</OME>")) {
                    var service = new loci.common.services.ServiceFactory().getInstance(loci.formats.services.OMEXMLService.class);
                    try (var reader = new loci.formats.ImageReader()) {
                        var store = service.createOMEXMLMetadata();
                        reader.setMetadataStore(store);
                        reader.setGroupFiles(false);
                        reader.setId(path.toString());
                        xml = service.getOMEXML(store);
                    }
                }
            }
            if (xml == null || xml.isBlank() || !xml.stripLeading().startsWith("<")) return null;
            var doc = parse(xml);
            var images = children(doc.getDocumentElement(),"Image");
            if (images.size()!=1) {
                logger.warn("Cannot associate a unique OME image with this field. Retaining QuPath calibration.");
                return null;
            }
            return new AcquisitionMetadata(doc);
        } catch (Exception | LinkageError error) {
            logger.warn("Could not read additional microscope metadata. Retaining QuPath calibration.",error);
            return null;
        }
    }

    private static Document parse(String xml) throws Exception {
        var f = DocumentBuilderFactory.newDefaultInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return f.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private static List<Element> children(Element parent,String name) {
        var list = new ArrayList<Element>();
        for (var n=parent.getFirstChild();n!=null;n=n.getNextSibling())
            if (n instanceof Element e && name.equals(e.getLocalName())) list.add(e);
        return list;
    }

    private static void copyAttributes(Element source, Element target, String... names) {
        for (var key:names) if(source.hasAttribute(key)) target.setAttribute(key,source.getAttribute(key));
    }

    void merge(Path store) {
        try {
            var file=store.resolve(XML);
            var target=parse(Files.readString(file));
            var root=target.getDocumentElement();
            var original=source.getDocumentElement();
            var image=children(root,"Image").getFirst();
            var input=children(original,"Image").getFirst();
            var pixels=children(image,"Pixels").getFirst();
            var oldPixels=children(input,"Pixels").getFirst();
            if (!children(original,"Instrument").isEmpty()) {
                children(root,"Instrument").forEach(root::removeChild);
                children(image,"InstrumentRef").forEach(image::removeChild);
                children(image,"ObjectiveSettings").forEach(image::removeChild);
                for(var instrument:children(original,"Instrument"))
                    root.insertBefore(target.importNode(instrument,true),image);
            }
            for(String key:List.of("AcquisitionDate","InstrumentRef","ObjectiveSettings","ImagingEnvironment"))
                for(var field:children(input,key)) {
                    children(image,key).forEach(image::removeChild);
                    image.insertBefore(target.importNode(field,true),key.equals("AcquisitionDate") ? image.getFirstChild() : pixels);
                }
            // The writer owns pixel type, dimensions, planes, calibration, names and display colors.
            var before=children(oldPixels,"Channel");
            var after=children(pixels,"Channel");
            if(before.size()==after.size()) {
                for(int c=0;c<after.size();c++) {
                    var channel=after.get(c);
                    var old=before.get(c);
                    copyAttributes(old,channel,"AcquisitionMode","ContrastMethod","IlluminationType","Fluor",
                            "ExcitationWavelength","ExcitationWavelengthUnit","EmissionWavelength","EmissionWavelengthUnit",
                            "PinholeSize","PinholeSizeUnit","NDFilter","PockelCellSetting");
                    for(String key:List.of("LightSourceSettings","DetectorSettings","FilterSetRef","LightPath"))
                        for(var field:children(old,key)) {
                            children(channel,key).forEach(channel::removeChild);
                            channel.appendChild(target.importNode(field,true));
                        }
                }
            } else logger.warn("Different channel layouts. Skipping unmatched channel metadata.");
            var keys=Set.of("samplerefractiveindex","pinholeairyunits");
            for(var annotations:children(original,"StructuredAnnotations")) {
                var out=target.createElementNS(root.getNamespaceURI(),"StructuredAnnotations");
                for(var annotation:children(annotations,"MapAnnotation")) {
                    var map=(Element)target.importNode(annotation,true);
                    for(var value:children(map,"Value")) {
                        for(var m:children(value,"M"))
                            if(!keys.contains(m.getAttribute("K").toLowerCase(Locale.ROOT))) value.removeChild(m);
                        if(!children(value,"M").isEmpty()) out.appendChild(map);
                    }
                }
                if(out.hasChildNodes()) root.appendChild(out);
            }
            var factory=TransformerFactory.newDefaultInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");
            var tmp=Files.createTempFile(file.getParent(),"acquisition-",".xml");
            try {
                factory.newTransformer().transform(new DOMSource(target),new StreamResult(tmp.toFile()));
                Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            } finally { Files.deleteIfExists(tmp); }
        } catch(Exception error) {
            logger.warn("Could not merge additional microscope fields. Keeping QuPath's original OME metadata.",error);
        }
    }
}
