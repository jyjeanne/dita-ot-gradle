<?xml version="1.0" encoding="UTF-8"?>
<!--
  Custom HTML5 XSLT Overrides

  Registered with <feature extension="dita.xsl.html5"/> in plugin.xml, so DITA-OT imports
  it after its own html5 stylesheets: templates here take precedence.

  Override only the hooks DITA-OT provides for customization (see
  plugins/org.dita.html5/xsl/topic.xsl and cover.xsl in your DITA-OT). Do not copy core templates.
-->
<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:xs="http://www.w3.org/2001/XMLSchema"
                version="2.0"
                exclude-result-prefixes="xs">

  <!-- args.html5.toc.class: DITA-OT passes it to the TOC page (cover.xsl) as OUTPUTCLASS -->
  <xsl:param name="OUTPUTCLASS" as="xs:string?"/>

  <!--
    Add the theme class to <body>. "addAttributesToBody" is DITA-OT's hook for extra
    <body> attributes. It runs after DITA-OT wrote its own class, and setting "class"
    again replaces it, so rebuild the classes DITA-OT computes and append ours:
    - topic pages (topic.xsl): the topic's @outputclass;
    - the TOC page (cover.xsl): the map's @outputclass and args.html5.toc.class.
    custom-style.css styles body.my-custom-theme.
  -->
  <xsl:template match="*" mode="addAttributesToBody">
    <xsl:variable name="dita-ot-classes" as="xs:string*" select="
        tokenize(@outputclass, '\s+'),
        tokenize(self::dita/*[contains(@class, ' topic/topic ')][1]/@outputclass, '\s+'),
        if (contains(@class, ' map/map ')) then tokenize($OUTPUTCLASS, '\s+') else ()"/>
    <xsl:attribute name="class"
                   select="string-join(distinct-values(($dita-ot-classes[normalize-space()], 'my-custom-theme')), ' ')"/>
  </xsl:template>

</xsl:stylesheet>
