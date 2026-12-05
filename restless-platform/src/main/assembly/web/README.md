<!--
restless-alfresco - Alfresco repository services over gRPC
Copyright (C) 2026 Saidone
SPDX-License-Identifier: GPL-3.0-only

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License, version 3,
as published by the Free Software Foundation.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program. If not, see <https://www.gnu.org/licenses/>.
-->

# Web resources that should override out-of-the-box files

Put here any web resources that should override out-of-the-box
web resources, such as favicon.ico. They will then end up in the 
*/web* directory in the AMP, and applied to the WAR, and override
any existing web resources in the Alfresco.WAR.

**Note**. Module dependency needs to be set to amp for the web resources to be applied by MMT:

`
<moduleDependency>
    <groupId>${project.groupId}</groupId>
    <artifactId>some-platform-jar</artifactId>
    <version>${project.version}</version>
    <type>amp</type>
</moduleDependency>
`
   
**Important**. New web resources should not be located here, but instead 
               in the usual place in the *src/main/resources/META-INF/resources* directory.
  
 
